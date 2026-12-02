package com.example.printer.service;

import com.example.printer.model.ErrorLevel;
import com.example.printer.model.ErrorLog;
import com.example.printer.model.JobStatus;
import com.example.printer.model.PrintJob;
import com.example.printer.model.Printer;
import com.example.printer.model.PrinterStatus;
import com.example.printer.model.Snapshot;
import com.example.printer.view.Views.CurrentJob;
import com.example.printer.view.Views.ErrorView;
import com.example.printer.view.Views.JobView;
import com.example.printer.view.Views.PrinterDetail;
import com.example.printer.view.Views.PrinterListItem;
import com.example.printer.view.Views.Summary;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 画面ごとに必要なデータを組み立てる（読み取り専用）。
 * シミュレーターから一度だけ snapshot を取り、その中で計算するので、
 * 途中で状態が変わっても1回のレスポンスの中身は食い違わない。
 */
@Service
public class PrinterQueryService {

    private final PrinterSimulator sim;

    public PrinterQueryService(PrinterSimulator sim) {
        this.sim = sim;
    }

    public Summary summary() {
        Snapshot s = sim.snapshot();
        List<Printer> ps = s.printers();
        return new Summary(
                ps.size(),
                countStatus(ps, PrinterStatus.PRINTING),
                countStatus(ps, PrinterStatus.IDLE),
                countStatus(ps, PrinterStatus.ERROR) + countStatus(ps, PrinterStatus.PAPER_OUT)
                        + countStatus(ps, PrinterStatus.TONER_OUT),
                countStatus(ps, PrinterStatus.OFFLINE),
                (int) s.jobs().stream().filter(j -> j.status() == JobStatus.PRINTING).count(),
                (int) s.jobs().stream().filter(j -> j.status() == JobStatus.WAITING).count(),
                (int) ps.stream().filter(p -> !p.lowToners().isEmpty()).count(),
                (int) s.errors().stream().filter(e -> !e.resolved()).count(),
                s.running());
    }

    /**
     * ダッシュボードのカード一覧。
     * @param status all / attention（エラー＋用紙切れ）/ printing / idle / error / paper_out / offline
     * @param q      名前・設置場所の部分一致検索
     */
    public List<PrinterListItem> printers(String status, String q) {
        Predicate<Printer> byStatus = printerFilter(status);
        String query = q == null ? "" : q.trim();
        Snapshot s = sim.snapshot();
        return s.printers().stream()
                .filter(byStatus)
                .filter(p -> query.isEmpty() || p.name().contains(query) || p.location().contains(query))
                .map(p -> new PrinterListItem(p.id(), p.name(), p.location(), p.color(), p.status(), p.toner(),
                        p.paper(), p.paperCapacity(),
                        CurrentJob.of(jobsOf(s, p.id(), JobStatus.PRINTING).findFirst().orElse(null)),
                        (int) jobsOf(s, p.id(), JobStatus.WAITING).count()))
                .toList();
    }

    public PrinterDetail printer(String id) {
        Snapshot s = sim.snapshot();
        Printer p = s.printers().stream().filter(x -> x.id().equals(id)).findFirst()
                .orElseThrow(() -> new NotFoundException("プリンターが見つかりません: " + id));
        List<PrintJob> queue = Stream.concat(jobsOf(s, id, JobStatus.PRINTING), jobsOf(s, id, JobStatus.WAITING))
                .toList();
        // 完了時刻が同じ（同じミリ秒）ときは、後から登録されたジョブを新しいものとして先に出す
        List<PrintJob> finished = new ArrayList<>(s.jobs().stream()
                .filter(j -> j.printerId().equals(id) && !j.isActive())
                .toList());
        Collections.reverse(finished);
        List<PrintJob> recent = finished.stream()
                .sorted(Comparator.comparing(PrintJob::finishedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .toList();
        List<ErrorLog> errors = s.errors().stream()
                .filter(e -> e.printerId().equals(id))
                .sorted(Comparator.comparing(ErrorLog::at).reversed())
                .toList();
        return new PrinterDetail(p, queue, recent, errors);
    }

    /** @param status active（印刷中＋順番待ち）/ all / printing / waiting / done / canceled */
    public List<JobView> jobs(String status) {
        String st = status == null || status.isBlank() ? "active" : status;
        Predicate<PrintJob> filter = switch (st) {
            case "active" -> PrintJob::isActive;
            case "all" -> j -> true;
            default -> {
                JobStatus js = parse(JobStatus.class, st, "ジョブの状態");
                yield j -> j.status() == js;
            }
        };
        Snapshot s = sim.snapshot();
        Map<String, String> names = printerNames(s);
        return s.jobs().stream().filter(filter).map(j -> JobView.of(j, names.get(j.printerId()))).toList();
    }

    /**
     * @param level      all / error / warning / info
     * @param unresolved true なら未対応のみ
     */
    public List<ErrorView> errors(String level, boolean unresolved) {
        Predicate<ErrorLog> byLevel;
        if (level == null || level.isBlank() || level.equals("all")) {
            byLevel = e -> true;
        } else {
            ErrorLevel lv = parse(ErrorLevel.class, level, "重要度");
            byLevel = e -> e.level() == lv;
        }
        Snapshot s = sim.snapshot();
        Map<String, String> names = printerNames(s);
        return s.errors().stream()
                .filter(byLevel)
                .filter(e -> !unresolved || !e.resolved())
                .sorted(Comparator.comparing(ErrorLog::at).reversed())
                .map(e -> ErrorView.of(e, names.get(e.printerId())))
                .toList();
    }

    // ---- 内部 ----

    private Predicate<Printer> printerFilter(String status) {
        if (status == null || status.isBlank() || status.equals("all")) {
            return p -> true;
        }
        if (status.equals("attention")) {
            return p -> p.status() == PrinterStatus.ERROR || p.status() == PrinterStatus.PAPER_OUT
                    || p.status() == PrinterStatus.TONER_OUT;
        }
        PrinterStatus ps = parse(PrinterStatus.class, status, "プリンターの状態");
        return p -> p.status() == ps;
    }

    private static int countStatus(List<Printer> ps, PrinterStatus s) {
        return (int) ps.stream().filter(p -> p.status() == s).count();
    }

    private static Stream<PrintJob> jobsOf(Snapshot s, String printerId, JobStatus status) {
        return s.jobs().stream().filter(j -> j.printerId().equals(printerId) && j.status() == status);
    }

    private static Map<String, String> printerNames(Snapshot s) {
        return s.printers().stream().collect(Collectors.toMap(Printer::id, Printer::name));
    }

    /** "paper_out" → PAPER_OUT のように、URL の小文字の値を enum に変換する */
    private static <E extends Enum<E>> E parse(Class<E> type, String value, String label) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(label + "の値が正しくありません: " + value);
        }
    }
}
