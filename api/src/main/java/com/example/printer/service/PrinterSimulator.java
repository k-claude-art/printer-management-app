package com.example.printer.service;

import com.example.printer.model.ErrorLevel;
import com.example.printer.model.ErrorLog;
import com.example.printer.model.NewPrinter;
import com.example.printer.model.JobStatus;
import com.example.printer.model.PrintJob;
import com.example.printer.model.Printer;
import com.example.printer.model.PrinterStatus;
import com.example.printer.model.Snapshot;
import com.example.printer.model.Toner;
import com.example.printer.model.TonerColor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.DoubleSupplier;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * プリンター・印刷ジョブ・エラー履歴をメモリ上で管理し、動きを再現（シミュレーション）する。
 * 本物のプリンターには接続しない。
 * 画面からの操作とタイマーが同時に動くため、公開メソッドはすべて synchronized にしている。
 */
@Service
public class PrinterSimulator {

    /** 1回の更新（tick）で印刷が進むページ数 */
    static final int PAGES_PER_TICK = 2;
    /** 1回の更新で紙詰まりが起きる確率（印刷中のプリンターごと） */
    static final double JAM_RATE = 0.01;
    /** トナー切れのエラーコード */
    static final String TONER_OUT_CODE = "E-301";

    private static final List<String> SAMPLE_DOCS =
            List.of("議事録.docx", "週報.xlsx", "契約書_控え.pdf", "社内報_12月号.pdf", "経費精算書.xlsx", "研修資料.pptx");
    private static final List<String> SAMPLE_OWNERS = List.of("佐藤", "鈴木", "高橋", "田中", "伊藤", "渡辺");

    private final DoubleSupplier random;
    private final AtomicInteger seq = new AtomicInteger(1000);
    private final List<Printer> printers = new ArrayList<>(MockData.printers());
    private final List<PrintJob> jobs = new ArrayList<>(MockData.jobs());
    private final List<ErrorLog> errors = new ArrayList<>(MockData.errors());
    private boolean running = true;
    /** プリンター ID の連番。削除した ID を使い回さないように、最大値から増やしていく */
    private final AtomicInteger printerSeq = new AtomicInteger(printers.stream()
            .mapToInt(p -> Integer.parseInt(p.id().substring(1))).max().orElse(0));

    /** 乱数はテストで差し替えられるように外から受け取る */
    public PrinterSimulator(DoubleSupplier random) {
        this.random = random;
    }

    // ---- 取得 ----

    public synchronized Snapshot snapshot() {
        return new Snapshot(List.copyOf(printers), List.copyOf(jobs), List.copyOf(errors), running, Instant.now());
    }

    public synchronized List<Printer> printers() {
        return List.copyOf(printers);
    }

    public synchronized Printer printer(String id) {
        return printers.stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> new NotFoundException("プリンターが見つかりません: " + id));
    }

    public synchronized List<PrintJob> jobs() {
        return List.copyOf(jobs);
    }

    public synchronized List<ErrorLog> errors() {
        return List.copyOf(errors);
    }

    // ---- シミュレーション ----

    public synchronized boolean isRunning() {
        return running;
    }

    public synchronized void setRunning(boolean running) {
        this.running = running;
    }

    /**
     * 初期データに戻す。公開デモで誰かがプリンターを消しても、定期的に元に戻せるようにする（DemoResetScheduler）。
     * ID の連番は戻さない（リセット前に画面で開いていた ID が別のプリンターを指さないように）。
     */
    public synchronized void reset() {
        printers.clear();
        printers.addAll(MockData.printers());
        jobs.clear();
        jobs.addAll(MockData.jobs());
        errors.clear();
        errors.addAll(MockData.errors());
        running = true;
    }

    /** タイマーから呼ばれる。停止中は何もしない。 */
    public synchronized void tickIfRunning() {
        if (running) {
            tick();
        }
    }

    /** 時間を1単位進める。テストからも直接呼べる。 */
    public synchronized void tick() {
        for (Printer p : List.copyOf(printers)) {
            if (p.status() == PrinterStatus.PRINTING || p.status() == PrinterStatus.IDLE) {
                advance(p.id());
            }
        }
    }

    private void advance(String printerId) {
        // トナーが空なら印刷できない
        if (!printer(printerId).emptyToners().isEmpty()) {
            markTonerOut(printerId);
            return;
        }

        PrintJob current = findJob(printerId, JobStatus.PRINTING);
        if (current == null) {
            PrintJob next = findJob(printerId, JobStatus.WAITING);
            if (next == null) {
                patchPrinter(printerId, p -> p.withStatus(PrinterStatus.IDLE));
                return;
            }
            current = next.withStatus(JobStatus.PRINTING);
            replaceJob(current);
        }

        // エラー解除後など、途中のジョブを再開するときも「印刷中」にする
        patchPrinter(printerId, p -> p.withStatus(PrinterStatus.PRINTING));
        Printer p = printer(printerId);

        if (random.getAsDouble() < JAM_RATE) {
            patchPrinter(printerId, x -> x.withStatus(PrinterStatus.ERROR));
            log(printerId, ErrorLevel.ERROR, "E-101", "紙詰まりが発生しました", false);
            return;
        }

        int step = Math.min(PAGES_PER_TICK, Math.min(current.pages() - current.printed(), p.paper()));
        if (step <= 0) {
            patchPrinter(printerId, x -> x.withStatus(PrinterStatus.PAPER_OUT));
            log(printerId, ErrorLevel.ERROR, "E-201", "用紙がなくなりました", false);
            return;
        }

        int printed = current.printed() + step;
        boolean finished = printed >= current.pages();
        PrintJob updated = current.withPrinted(printed);
        replaceJob(finished ? updated.finish(JobStatus.DONE, Instant.now()) : updated);
        consume(p, step);
        if (finished) {
            startNextOrIdle(printerId);
        }
    }

    /**
     * ジョブが終わった直後に、次のジョブを印刷中にする（なければ待機中にする）。
     * 次の tick まで待つと「印刷中なのに印刷中のジョブがない」状態が一瞬できてしまうため。
     */
    private void startNextOrIdle(String printerId) {
        if (printer(printerId).status() != PrinterStatus.PRINTING) {
            return; // 用紙切れになった場合などはそのまま
        }
        PrintJob next = findJob(printerId, JobStatus.WAITING);
        if (next != null) {
            replaceJob(next.withStatus(JobStatus.PRINTING));
        } else {
            patchPrinter(printerId, x -> x.withStatus(PrinterStatus.IDLE));
        }
    }

    /** 用紙とトナーを減らし、残量少の警告を出す */
    private void consume(Printer p, int pages) {
        List<TonerColor> before = p.lowToners();
        Toner toner = p.toner().with(TonerColor.BLACK, Math.max(0, p.toner().black() - pages * 0.4));
        if (p.color()) {
            for (TonerColor c : List.of(TonerColor.CYAN, TonerColor.MAGENTA, TonerColor.YELLOW)) {
                toner = toner.with(c, Math.max(0, toner.get(c) - pages * 0.2));
            }
        }
        int paper = p.paper() - pages;
        Printer updated = p.withToner(toner).withPaper(paper);
        patchPrinter(p.id(), x -> updated);

        for (TonerColor c : updated.lowToners()) {
            if (!before.contains(c)) {
                log(p.id(), ErrorLevel.WARNING, "W-301", c.label() + "のトナー残量が少なくなっています", false);
            }
        }
        if (!updated.emptyToners().isEmpty()) {
            markTonerOut(p.id());
        } else if (paper <= 0) {
            patchPrinter(p.id(), x -> x.withStatus(PrinterStatus.PAPER_OUT));
            log(p.id(), ErrorLevel.ERROR, "E-201", "用紙がなくなりました", false);
        }
    }

    /** 「トナー切れ」にして、空の色ごとにエラーを記録する（同じ色の未対応エラーがあれば重ねて記録しない） */
    private void markTonerOut(String printerId) {
        patchPrinter(printerId, x -> x.withStatus(PrinterStatus.TONER_OUT));
        for (TonerColor c : printer(printerId).emptyToners()) {
            boolean logged = errors.stream().anyMatch(e -> e.printerId().equals(printerId)
                    && e.code().equals(TONER_OUT_CODE) && e.message().startsWith(c.label()) && !e.resolved());
            if (!logged) {
                log(printerId, ErrorLevel.ERROR, TONER_OUT_CODE, c.label() + "のトナーがなくなりました", false);
            }
        }
    }

    // ---- 操作 ----

    public synchronized PrintJob addTestJob(String printerId) {
        printer(printerId); // 存在チェック（なければ 404）
        String doc = SAMPLE_DOCS.get((int) (random.getAsDouble() * SAMPLE_DOCS.size()));
        String owner = SAMPLE_OWNERS.get((int) (random.getAsDouble() * SAMPLE_OWNERS.size()));
        int pages = 1 + (int) (random.getAsDouble() * 20);
        PrintJob job = new PrintJob("j" + seq.incrementAndGet(), printerId, doc, owner, pages, 0,
                JobStatus.WAITING, Instant.now(), null);
        jobs.add(job);
        return job;
    }

    public synchronized void cancelJob(String jobId) {
        PrintJob job = job(jobId);
        if (job.isActive()) {
            replaceJob(job.finish(JobStatus.CANCELED, Instant.now()));
        }
    }

    /** 順番待ちのジョブを同じプリンターの中で上(-1)・下(+1)に動かす */
    public synchronized void moveJob(String jobId, int direction) {
        PrintJob job = job(jobId);
        if (job.status() != JobStatus.WAITING) {
            return;
        }
        List<Integer> idx = IntStream.range(0, jobs.size())
                .filter(i -> jobs.get(i).printerId().equals(job.printerId())
                        && jobs.get(i).status() == JobStatus.WAITING)
                .boxed().toList();
        int pos = idx.indexOf(jobs.indexOf(job));
        int target = pos + Integer.signum(direction);
        if (target < 0 || target >= idx.size()) {
            return;
        }
        Collections.swap(jobs, idx.get(pos), idx.get(target));
    }

    public synchronized void refillPaper(String printerId) {
        Printer p = printer(printerId);
        PrinterStatus status = p.status() == PrinterStatus.PAPER_OUT ? PrinterStatus.IDLE : p.status();
        patchPrinter(printerId, x -> x.withPaper(x.paperCapacity()).withStatus(status));
        resolveWhere(printerId, e -> e.code().equals("E-201"));
        log(printerId, ErrorLevel.INFO, "I-002", "用紙が補充されました", true);
    }

    public synchronized void replaceToner(String printerId, TonerColor color) {
        printer(printerId);
        patchPrinter(printerId, x -> x.withToner(x.toner().with(color, 100)));
        resolveWhere(printerId, e -> (e.code().equals("W-301") || e.code().equals(TONER_OUT_CODE))
                && e.message().startsWith(color.label()));
        log(printerId, ErrorLevel.INFO, "I-001", "トナー（" + color.label() + "）が交換されました", true);

        // 空の色がなくなれば、トナー切れから待機中に戻す
        Printer p = printer(printerId);
        if (p.status() == PrinterStatus.TONER_OUT && p.emptyToners().isEmpty()) {
            patchPrinter(printerId, x -> x.withStatus(PrinterStatus.IDLE));
        }
    }

    public synchronized void resolveError(String errorId) {
        ErrorLog err = errors.stream().filter(e -> e.id().equals(errorId)).findFirst()
                .orElseThrow(() -> new NotFoundException("エラー履歴が見つかりません: " + errorId));
        if (err.code().equals("E-201")) {
            refillPaper(err.printerId());
            return;
        }
        if (err.code().equals(TONER_OUT_CODE)) {
            // メッセージ先頭の色名から、どの色を交換するかを決める
            for (TonerColor c : TonerColor.values()) {
                if (err.message().startsWith(c.label())) {
                    replaceToner(err.printerId(), c);
                    return;
                }
            }
        }
        errors.replaceAll(e -> e.id().equals(errorId) ? e.resolve() : e);
        recover(err.printerId());
    }

    /**
     * 紙詰まり・通信エラーをまとめて解除（用紙切れなら補充）。
     * トナー切れは交換しないと直らないので、ここでは解除しない。
     */
    public synchronized void clearErrors(String printerId) {
        Printer p = printer(printerId);
        if (p.status() == PrinterStatus.PAPER_OUT) {
            refillPaper(printerId);
            return;
        }
        if (p.status() == PrinterStatus.TONER_OUT) {
            return;
        }
        resolveWhere(printerId, e -> e.level() == ErrorLevel.ERROR && !isSupplyError(e));
        recover(printerId);
    }

    /** 消耗品（用紙・トナー）の補充でしか直らないエラーか */
    private static boolean isSupplyError(ErrorLog e) {
        return e.code().equals("E-201") || e.code().equals(TONER_OUT_CODE);
    }

    private void recover(String printerId) {
        Printer p = printer(printerId);
        boolean stillBroken = errors.stream().anyMatch(e -> e.printerId().equals(printerId)
                && e.level() == ErrorLevel.ERROR && !e.resolved() && !isSupplyError(e));
        if (!stillBroken && (p.status() == PrinterStatus.ERROR || p.status() == PrinterStatus.OFFLINE)) {
            patchPrinter(printerId, x -> x.withStatus(PrinterStatus.IDLE));
        }
    }

    // ---- プリンターの登録・更新・削除（設定画面） ----

    /** 新しいプリンターを登録する。待機中・トナー満タン・用紙満載で追加する */
    public synchronized Printer addPrinter(NewPrinter req) {
        validate(req, null);
        Toner toner = req.color() ? new Toner(100, 100, 100, 100) : new Toner(100, 0, 0, 0);
        Printer p = new Printer("p" + printerSeq.incrementAndGet(), trim(req.name()), trim(req.model()),
                trim(req.location()), trim(req.ip()), req.color(), PrinterStatus.IDLE, toner,
                req.paperCapacity(), req.paperCapacity());
        printers.add(p);
        log(p.id(), ErrorLevel.INFO, "I-003", "プリンターが登録されました", true);
        return p;
    }

    /**
     * 登録済みのプリンターの情報（名前・機種・場所・IP・種類・給紙トレイ）を更新する。
     * ID・状態・トナー残量はそのまま。ただし、
     * - 給紙トレイを小さくしたら、入りきらない用紙は減らす
     * - モノクロ→カラーにしたら、カラーのトナーは新しく入れたもの（100%）とする
     * - カラー→モノクロにしたら、使わなくなる色は 0 にする（カラーが空でトナー切れだった場合は待機中に戻す）
     */
    public synchronized Printer updatePrinter(String printerId, NewPrinter req) {
        Printer old = printer(printerId); // 存在チェック（なければ 404）
        validate(req, printerId);

        Toner toner = old.toner();
        if (req.color() && !old.color()) {
            toner = new Toner(toner.black(), 100, 100, 100);
        } else if (!req.color() && old.color()) {
            toner = new Toner(toner.black(), 0, 0, 0);
        }
        Printer updated = new Printer(printerId, trim(req.name()), trim(req.model()), trim(req.location()),
                trim(req.ip()), req.color(), old.status(), toner,
                Math.min(old.paper(), req.paperCapacity()), req.paperCapacity());
        if (updated.status() == PrinterStatus.TONER_OUT && updated.emptyToners().isEmpty()) {
            updated = updated.withStatus(PrinterStatus.IDLE);
        }
        Printer result = updated;
        patchPrinter(printerId, x -> result);
        if (!req.color() && old.color()) {
            // 使わなくなった色の「残量少」「トナー切れ」は対応済みにする
            resolveWhere(printerId, e -> (e.code().equals("W-301") || e.code().equals(TONER_OUT_CODE))
                    && !e.message().startsWith(TonerColor.BLACK.label()));
        }
        log(printerId, ErrorLevel.INFO, "I-004", "プリンター情報が更新されました", true);
        return result;
    }

    /**
     * 登録・更新の入力チェック。形が正しくなければ 400、ほかのプリンターと IP が同じなら 409。
     * @param selfId 更新のときは自分の ID（自分の IP とは重複扱いしない）。登録のときは null
     */
    private void validate(NewPrinter req, String selfId) {
        String name = trim(req.name());
        String ip = trim(req.ip());
        if (name.isEmpty() || name.length() > 30) {
            throw new BadRequestException("名前は1〜30文字で入力してください");
        }
        if (!IPV4.matcher(ip).matches()) {
            throw new BadRequestException("IP アドレスの形式が正しくありません: " + ip);
        }
        if (req.paperCapacity() < 50 || req.paperCapacity() > 5000) {
            throw new BadRequestException("給紙トレイの枚数は50〜5000で入力してください");
        }
        if (printers.stream().anyMatch(p -> p.ip().equals(ip) && !p.id().equals(selfId))) {
            throw new ConflictException("同じ IP アドレスのプリンターが登録されています: " + ip);
        }
    }

    /** プリンターを削除する。そのプリンターのジョブとエラー履歴も消す。印刷中なら削除できない */
    public synchronized void removePrinter(String printerId) {
        printer(printerId); // 存在チェック（なければ 404）
        if (findJob(printerId, JobStatus.PRINTING) != null) {
            throw new ConflictException("印刷中のジョブがあるため削除できません: " + printerId);
        }
        printers.removeIf(p -> p.id().equals(printerId));
        jobs.removeIf(j -> j.printerId().equals(printerId));
        errors.removeIf(e -> e.printerId().equals(printerId));
    }

    private static final Pattern IPV4 =
            Pattern.compile("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");

    private static String trim(String s) {
        return s == null ? "" : s.strip();
    }

    // ---- 内部ヘルパー ----

    private PrintJob job(String jobId) {
        return jobs.stream().filter(j -> j.id().equals(jobId)).findFirst()
                .orElseThrow(() -> new NotFoundException("ジョブが見つかりません: " + jobId));
    }

    private PrintJob findJob(String printerId, JobStatus status) {
        return jobs.stream().filter(j -> j.printerId().equals(printerId) && j.status() == status)
                .findFirst().orElse(null);
    }

    private void patchPrinter(String id, UnaryOperator<Printer> f) {
        printers.replaceAll(p -> p.id().equals(id) ? f.apply(p) : p);
    }

    private void replaceJob(PrintJob job) {
        jobs.replaceAll(j -> j.id().equals(job.id()) ? job : j);
    }

    private void resolveWhere(String printerId, Predicate<ErrorLog> cond) {
        errors.replaceAll(e -> e.printerId().equals(printerId) && cond.test(e) ? e.resolve() : e);
    }

    private void log(String printerId, ErrorLevel level, String code, String message, boolean resolved) {
        errors.add(0, new ErrorLog("e" + seq.incrementAndGet(), printerId, Instant.now(), level, code, message, resolved));
    }
}
