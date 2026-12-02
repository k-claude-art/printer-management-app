package com.example.printer.service;

import com.example.printer.model.ErrorLog;
import com.example.printer.model.NewPrinter;
import com.example.printer.model.JobStatus;
import com.example.printer.model.PrintJob;
import com.example.printer.model.Printer;
import com.example.printer.model.PrinterStatus;
import com.example.printer.model.TonerColor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PrinterSimulatorTest {

    /** 乱数の値。0.5 なら紙詰まりは起きない（JAM_RATE = 0.01） */
    private double randomValue;
    private PrinterSimulator sim;

    @BeforeEach
    void setUp() {
        randomValue = 0.5;
        sim = new PrinterSimulator(() -> randomValue);
    }

    private PrintJob job(String id) {
        return sim.jobs().stream().filter(j -> j.id().equals(id)).findFirst().orElseThrow();
    }

    private ErrorLog error(String id) {
        return sim.errors().stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow();
    }

    private List<String> waitingOrder(String printerId) {
        return sim.jobs().stream()
                .filter(j -> j.printerId().equals(printerId) && j.status() == JobStatus.WAITING)
                .map(PrintJob::id).toList();
    }

    @Test
    @DisplayName("tick で印刷中のジョブが進み、用紙が減る")
    void tickAdvancesJob() {
        int before = job("j101").printed();
        int paper = sim.printer("p1").paper();
        sim.tick();
        assertThat(job("j101").printed()).isEqualTo(before + 2);
        assertThat(sim.printer("p1").paper()).isEqualTo(paper - 2);
    }

    @Test
    @DisplayName("ジョブが終わると次の順番待ちジョブが印刷される")
    void nextJobStarts() {
        for (int i = 0; i < 10; i++) sim.tick(); // j101 は残り15ページ
        assertThat(job("j101").status()).isEqualTo(JobStatus.DONE);
        assertThat(job("j101").finishedAt()).isNotNull();
        assertThat(job("j102").status()).isEqualTo(JobStatus.PRINTING);
    }

    @Test
    @DisplayName("ジョブが終わったその瞬間に次のジョブが印刷中になる（「印刷中なのにジョブなし」にならない）")
    void noGapBetweenJobs() {
        while (job("j101").status() != JobStatus.DONE) sim.tick();
        assertThat(job("j102").status()).isEqualTo(JobStatus.PRINTING);
        assertThat(sim.printer("p1").status()).isEqualTo(PrinterStatus.PRINTING);
    }

    @Test
    @DisplayName("最後のジョブが終わったその瞬間に待機中になる")
    void idleRightAfterLastJob() {
        PrintJob added = sim.addTestJob("p3"); // p3 はジョブなしの待機中
        while (job(added.id()).status() != JobStatus.DONE) sim.tick();
        assertThat(sim.printer("p3").status()).isEqualTo(PrinterStatus.IDLE);
    }

    @Test
    @DisplayName("エラー中・用紙切れのプリンターは進まない")
    void brokenPrintersDoNotAdvance() {
        int before = job("j401").printed();
        sim.tick();
        assertThat(job("j401").printed()).isEqualTo(before);
        assertThat(job("j501").status()).isEqualTo(JobStatus.WAITING);
    }

    @Test
    @DisplayName("用紙がなくなると用紙切れになり、エラー履歴に残る")
    void paperRunsOut() {
        for (int i = 0; i < 6; i++) sim.addTestJob("p8");
        for (int i = 0; i < 100 && sim.printer("p8").status() != PrinterStatus.PAPER_OUT; i++) sim.tick();
        assertThat(sim.printer("p8").status()).isEqualTo(PrinterStatus.PAPER_OUT);
        assertThat(sim.errors()).anyMatch(e -> e.printerId().equals("p8") && e.code().equals("E-201") && !e.resolved());
    }

    /** p2（ブラック残り18%）を、トナー切れになるまで印刷させる */
    private void runOutOfBlackOnP2() {
        sim.refillPaper("p2"); // 先に用紙切れにならないように
        for (int i = 0; i < 6; i++) sim.addTestJob("p2");
        for (int i = 0; i < 200 && sim.printer("p2").status() != PrinterStatus.TONER_OUT; i++) {
            if (sim.printer("p2").status() == PrinterStatus.PAPER_OUT) sim.refillPaper("p2");
            sim.tick();
        }
    }

    @Test
    @DisplayName("トナーが0%になると「トナー切れ」になって印刷が止まり、エラー履歴に残る")
    void tonerRunsOut() {
        runOutOfBlackOnP2();
        assertThat(sim.printer("p2").status()).isEqualTo(PrinterStatus.TONER_OUT);
        assertThat(sim.printer("p2").toner().black()).isZero();
        assertThat(sim.errors()).anyMatch(e -> e.printerId().equals("p2") && e.code().equals("E-301")
                && e.message().startsWith("ブラック") && !e.resolved());

        PrintJob current = sim.jobs().stream()
                .filter(j -> j.printerId().equals("p2") && j.status() == JobStatus.PRINTING).findFirst().orElseThrow();
        sim.tick();
        assertThat(job(current.id()).printed()).isEqualTo(current.printed()); // 止まったまま
    }

    @Test
    @DisplayName("トナー切れはエラー解除では直らない。切れた色を交換すると待機中に戻る")
    void replaceEmptyToner() {
        runOutOfBlackOnP2();
        sim.clearErrors("p2");
        assertThat(sim.printer("p2").status()).isEqualTo(PrinterStatus.TONER_OUT);

        sim.replaceToner("p2", TonerColor.BLACK);
        assertThat(sim.printer("p2").status()).isEqualTo(PrinterStatus.IDLE);
        assertThat(sim.errors()).noneMatch(e -> e.printerId().equals("p2") && e.code().equals("E-301") && !e.resolved());
        sim.tick();
        assertThat(sim.printer("p2").status()).isEqualTo(PrinterStatus.PRINTING);
    }

    @Test
    @DisplayName("トナー切れのエラーを「対応済み」にすると、その色のトナーを交換したことになる")
    void resolveTonerOutError() {
        runOutOfBlackOnP2();
        ErrorLog e301 = sim.errors().stream().filter(e -> e.code().equals("E-301") && !e.resolved()).findFirst().orElseThrow();
        sim.resolveError(e301.id());
        assertThat(sim.printer("p2").toner().black()).isEqualTo(100);
        assertThat(sim.printer("p2").status()).isEqualTo(PrinterStatus.IDLE);
    }

    @Test
    @DisplayName("用紙を補充すると待機中に戻り、用紙切れエラーが対応済みになる")
    void refillPaper() {
        sim.refillPaper("p5");
        Printer p = sim.printer("p5");
        assertThat(p.status()).isEqualTo(PrinterStatus.IDLE);
        assertThat(p.paper()).isEqualTo(250);
        assertThat(error("e2").resolved()).isTrue();
    }

    @Test
    @DisplayName("紙詰まりを解除すると、途中のジョブが再開して印刷中になる")
    void clearJamResumes() {
        sim.clearErrors("p4");
        assertThat(sim.printer("p4").status()).isEqualTo(PrinterStatus.IDLE);
        sim.tick();
        assertThat(sim.printer("p4").status()).isEqualTo(PrinterStatus.PRINTING);
    }

    @Test
    @DisplayName("オフラインのプリンターは再接続で待機中になる")
    void reconnectOffline() {
        sim.clearErrors("p7");
        assertThat(sim.printer("p7").status()).isEqualTo(PrinterStatus.IDLE);
        assertThat(error("e3").resolved()).isTrue();
    }

    @Test
    @DisplayName("順番待ちのジョブを並べ替えられる。先頭はそれ以上上がらない")
    void moveJob() {
        assertThat(waitingOrder("p2")).containsExactly("j202", "j203", "j204");
        sim.moveJob("j204", -1);
        assertThat(waitingOrder("p2")).containsExactly("j202", "j204", "j203");
        sim.moveJob("j202", -1);
        assertThat(waitingOrder("p2")).containsExactly("j202", "j204", "j203");
    }

    @Test
    @DisplayName("トナー交換で100%になり、残量少の警告が対応済みになる")
    void replaceToner() {
        sim.replaceToner("p2", TonerColor.MAGENTA);
        assertThat(sim.printer("p2").toner().magenta()).isEqualTo(100);
        assertThat(error("e4").resolved()).isTrue();
    }

    @Test
    @DisplayName("一定の確率で紙詰まりが起きる")
    void paperJam() {
        randomValue = 0; // 必ず紙詰まり
        sim.tick();
        assertThat(sim.printer("p1").status()).isEqualTo(PrinterStatus.ERROR);
        assertThat(sim.errors().get(0).code()).isEqualTo("E-101");
    }

    @Test
    @DisplayName("ジョブをキャンセルできる")
    void cancelJob() {
        sim.cancelJob("j203");
        assertThat(job("j203").status()).isEqualTo(JobStatus.CANCELED);
    }

    @Test
    @DisplayName("停止中は tickIfRunning で進まない")
    void stoppedDoesNotTick() {
        sim.setRunning(false);
        int before = job("j101").printed();
        sim.tickIfRunning();
        assertThat(job("j101").printed()).isEqualTo(before);
    }

    @Test
    @DisplayName("存在しない ID は NotFoundException")
    void notFound() {
        assertThatThrownBy(() -> sim.printer("nope")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> sim.cancelJob("nope")).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> sim.resolveError("nope")).isInstanceOf(NotFoundException.class);
    }

    // ---- プリンターの登録・削除 ----

    private static NewPrinter newPrinter(String ip) {
        return new NewPrinter("人事部 複合機", "LX-5200C", "本社 2F 人事部", ip, true, 500);
    }

    @Test
    @DisplayName("プリンターを登録すると、新しい ID・待機中・トナー満タン・用紙満載で追加される")
    void addPrinter() {
        Printer p = sim.addPrinter(newPrinter("192.168.10.30"));
        assertThat(p.id()).isEqualTo("p9");
        assertThat(p.status()).isEqualTo(PrinterStatus.IDLE);
        assertThat(p.toner().get(TonerColor.MAGENTA)).isEqualTo(100);
        assertThat(p.paper()).isEqualTo(500);
        assertThat(sim.printers()).hasSize(9);
        assertThat(sim.printer("p9").name()).isEqualTo("人事部 複合機");
    }

    @Test
    @DisplayName("登録した前後の空白は取り除く。モノクロ機はブラックだけ満タン")
    void addMonoPrinterTrims() {
        Printer p = sim.addPrinter(new NewPrinter("  人事部 モノクロ ", "LX-3100M", "本社 2F", "192.168.10.31", false, 250));
        assertThat(p.name()).isEqualTo("人事部 モノクロ");
        assertThat(p.toner().get(TonerColor.BLACK)).isEqualTo(100);
        assertThat(p.toner().get(TonerColor.CYAN)).isZero();
    }

    @Test
    @DisplayName("名前が空・IP の形が違う・用紙の枚数が範囲外なら BadRequestException")
    void addPrinterValidation() {
        assertThatThrownBy(() -> sim.addPrinter(new NewPrinter(" ", "M", "L", "192.168.10.30", true, 500)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> sim.addPrinter(newPrinter("192.168.10")))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> sim.addPrinter(newPrinter("192.168.10.256")))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> sim.addPrinter(new NewPrinter("A", "M", "L", "192.168.10.30", true, 0)))
                .isInstanceOf(BadRequestException.class);
        assertThat(sim.printers()).hasSize(8);
    }

    @Test
    @DisplayName("同じ IP アドレスのプリンターは登録できない（ConflictException）")
    void addPrinterDuplicateIp() {
        assertThatThrownBy(() -> sim.addPrinter(newPrinter("192.168.10.21")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    @DisplayName("プリンターを削除すると、そのジョブとエラー履歴も消える")
    void removePrinter() {
        sim.removePrinter("p6");
        assertThat(sim.printers()).extracting(Printer::id).doesNotContain("p6");
        assertThat(sim.jobs()).noneMatch(j -> j.printerId().equals("p6"));
        assertThat(sim.errors()).noneMatch(e -> e.printerId().equals("p6"));
        assertThatThrownBy(() -> sim.removePrinter("p6")).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("印刷中のジョブがあるプリンターは削除できない（ConflictException）")
    void removePrintingPrinter() {
        assertThatThrownBy(() -> sim.removePrinter("p1")).isInstanceOf(ConflictException.class);
        assertThat(sim.printers()).extracting(Printer::id).contains("p1");
    }

    @Test
    @DisplayName("削除した後に登録しても、ID は使い回さない")
    void idNotReused() {
        sim.addPrinter(newPrinter("192.168.10.30"));
        sim.removePrinter("p9");
        assertThat(sim.addPrinter(newPrinter("192.168.10.30")).id()).isEqualTo("p10");
    }

    // ---- プリンター情報の更新 ----

    @Test
    @DisplayName("プリンター情報を更新すると、名前・機種・場所・IP が変わる。ID・状態・残量はそのまま")
    void updatePrinter() {
        Printer before = sim.printer("p6");
        Printer p = sim.updatePrinter("p6", new NewPrinter(" 会議室B プリンター ", "LX-1300C", "本社 2F 会議室B",
                "192.168.10.40", true, before.paperCapacity()));
        assertThat(p.id()).isEqualTo("p6");
        assertThat(p.name()).isEqualTo("会議室B プリンター");
        assertThat(p.model()).isEqualTo("LX-1300C");
        assertThat(p.location()).isEqualTo("本社 2F 会議室B");
        assertThat(p.ip()).isEqualTo("192.168.10.40");
        assertThat(p.status()).isEqualTo(before.status());
        assertThat(p.toner()).isEqualTo(before.toner());
        assertThat(p.paper()).isEqualTo(before.paper());
        assertThat(sim.printer("p6").name()).isEqualTo("会議室B プリンター");
    }

    @Test
    @DisplayName("IP を変えずに更新できる。ほかのプリンターと同じ IP にはできない（ConflictException）")
    void updatePrinterIp() {
        Printer p6 = sim.printer("p6");
        sim.updatePrinter("p6", new NewPrinter("会議室A", p6.model(), p6.location(), p6.ip(), true, p6.paperCapacity()));
        assertThat(sim.printer("p6").name()).isEqualTo("会議室A");
        assertThatThrownBy(() -> sim.updatePrinter("p6",
                new NewPrinter("会議室A", "M", "L", "192.168.10.21", true, 500)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    @DisplayName("更新でも入力チェックをする。ない ID は NotFoundException")
    void updatePrinterValidation() {
        assertThatThrownBy(() -> sim.updatePrinter("p6", new NewPrinter("", "M", "L", "192.168.10.26", true, 500)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> sim.updatePrinter("p6", new NewPrinter("A", "M", "L", "999.1.1.1", true, 500)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> sim.updatePrinter("nope", newPrinter("192.168.10.30")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("給紙トレイを小さくすると、入りきらない用紙は減らす")
    void updatePrinterCapacity() {
        Printer p1 = sim.printer("p1"); // 用紙 420 / 500
        sim.updatePrinter("p1", new NewPrinter(p1.name(), p1.model(), p1.location(), p1.ip(), true, 300));
        assertThat(sim.printer("p1").paperCapacity()).isEqualTo(300);
        assertThat(sim.printer("p1").paper()).isEqualTo(300);
    }

    @Test
    @DisplayName("モノクロ→カラーにするとカラーのトナーは満タン、カラー→モノクロにするとカラーのトナーは 0")
    void updatePrinterColor() {
        Printer p3 = sim.printer("p3"); // モノクロ
        sim.updatePrinter("p3", new NewPrinter(p3.name(), p3.model(), p3.location(), p3.ip(), true, p3.paperCapacity()));
        assertThat(sim.printer("p3").color()).isTrue();
        assertThat(sim.printer("p3").toner().get(TonerColor.CYAN)).isEqualTo(100);
        assertThat(sim.printer("p3").toner().get(TonerColor.BLACK)).isEqualTo(p3.toner().black());

        Printer p6 = sim.printer("p6"); // カラー
        sim.updatePrinter("p6", new NewPrinter(p6.name(), p6.model(), p6.location(), p6.ip(), false, p6.paperCapacity()));
        assertThat(sim.printer("p6").color()).isFalse();
        assertThat(sim.printer("p6").toner().get(TonerColor.CYAN)).isZero();
        assertThat(sim.printer("p6").lowToners()).isEmpty(); // 使わない色は「残量少」にしない
    }

    // ---- デモのリセット ----

    @Test
    @DisplayName("reset で初期データに戻る（公開デモを誰かが壊しても元に戻せる）")
    void reset() {
        int jobs = sim.jobs().size();
        int errors = sim.errors().size();
        sim.removePrinter("p6");
        sim.addPrinter(newPrinter("192.168.10.30"));
        sim.addTestJob("p3");
        sim.setRunning(false);

        sim.reset();

        assertThat(sim.printers()).extracting(Printer::id)
                .containsExactly("p1", "p2", "p3", "p4", "p5", "p6", "p7", "p8");
        assertThat(sim.jobs()).hasSize(jobs);
        assertThat(sim.errors()).hasSize(errors);
        assertThat(sim.isRunning()).isTrue();
    }

    @Test
    @DisplayName("reset の後に登録しても、リセット前に使った ID は使い回さない")
    void resetKeepsIdSequence() {
        sim.addPrinter(newPrinter("192.168.10.30")); // p9
        sim.reset();
        assertThat(sim.addPrinter(newPrinter("192.168.10.30")).id()).isEqualTo("p10");
    }
}
