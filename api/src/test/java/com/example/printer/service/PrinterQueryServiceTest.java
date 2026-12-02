package com.example.printer.service;

import com.example.printer.model.JobStatus;
import com.example.printer.model.PrintJob;
import com.example.printer.model.PrinterStatus;
import com.example.printer.view.Views.PrinterDetail;
import com.example.printer.view.Views.PrinterListItem;
import com.example.printer.view.Views.Summary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PrinterQueryServiceTest {

    private PrinterSimulator sim;
    private PrinterQueryService query;

    @BeforeEach
    void setUp() {
        sim = new PrinterSimulator(() -> 0.5);
        query = new PrinterQueryService(sim);
    }

    @Test
    @DisplayName("集計：初期データの台数と件数")
    void summary() {
        Summary s = query.summary();
        assertThat(s.totalPrinters()).isEqualTo(8);
        assertThat(s.printing()).isEqualTo(3);
        assertThat(s.idle()).isEqualTo(2);
        assertThat(s.attention()).isEqualTo(2); // エラー1 + 用紙切れ1
        assertThat(s.offline()).isEqualTo(1);
        assertThat(s.printingJobs()).isEqualTo(4);
        assertThat(s.waitingJobs()).isEqualTo(8);
        assertThat(s.lowToner()).isEqualTo(2);
        assertThat(s.unresolvedErrors()).isEqualTo(5);
        assertThat(s.running()).isTrue();
    }

    @Test
    @DisplayName("一覧：カードに印刷中ジョブと待ち件数が付く")
    void listItem() {
        PrinterListItem p1 = query.printers("all", null).get(0);
        assertThat(p1.id()).isEqualTo("p1");
        assertThat(p1.currentJob().id()).isEqualTo("j101");
        assertThat(p1.waitingJobs()).isEqualTo(2);
        PrinterListItem p3 = query.printers("idle", null).get(0);
        assertThat(p3.currentJob()).isNull();
    }

    @Test
    @DisplayName("一覧：状態での絞り込み（attention はエラー＋用紙切れ）")
    void filterByStatus() {
        assertThat(query.printers("attention", null)).extracting(PrinterListItem::id).containsExactly("p4", "p5");
        assertThat(query.printers("paper_out", null)).extracting(PrinterListItem::id).containsExactly("p5");
        assertThat(query.printers("all", null)).hasSize(8);
    }

    @Test
    @DisplayName("一覧：名前・設置場所での検索")
    void search() {
        assertThat(query.printers("all", "物流")).extracting(PrinterListItem::id).containsExactly("p7", "p8");
        assertThat(query.printers("all", "  営業 ")).extracting(PrinterListItem::id).containsExactly("p2");
        assertThat(query.printers("all", "存在しない")).isEmpty();
    }

    @Test
    @DisplayName("一覧：正しくない状態は 400")
    void badStatus() {
        assertThatThrownBy(() -> query.printers("broken", null)).isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("詳細：キューは印刷中 → 順番待ちの順。そのプリンターのデータだけが入る")
    void detail() {
        PrinterDetail d = query.printer("p2");
        assertThat(d.printer().name()).isEqualTo("営業部 複合機");
        assertThat(d.queue()).extracting(PrintJob::id).containsExactly("j201", "j202", "j203", "j204");
        assertThat(d.queue().get(0).status()).isEqualTo(JobStatus.PRINTING);
        assertThat(d.errors()).allMatch(e -> e.printerId().equals("p2"));
        assertThat(d.recent()).isEmpty();
    }

    @Test
    @DisplayName("詳細：完了したジョブは最近の履歴に新しい順で入る")
    void detailRecent() {
        sim.cancelJob("j102");
        sim.cancelJob("j103");
        List<PrintJob> recent = query.printer("p1").recent();
        assertThat(recent).extracting(PrintJob::id).containsExactly("j103", "j102");
    }

    @Test
    @DisplayName("詳細：ない ID は 404")
    void detailNotFound() {
        assertThatThrownBy(() -> query.printer("nope")).isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("ジョブ一覧：状態で絞り込み、プリンター名が付く")
    void jobs() {
        assertThat(query.jobs("active")).hasSize(12);
        assertThat(query.jobs("done")).hasSize(2);
        assertThat(query.jobs("all")).hasSize(14);
        assertThat(query.jobs("waiting").get(0).printerName()).isEqualTo("総務部 複合機");
        assertThatThrownBy(() -> query.jobs("broken")).isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("エラー履歴：重要度・未対応で絞り込み、新しい順")
    void errors() {
        assertThat(query.errors("all", false)).hasSize(7);
        assertThat(query.errors("error", true)).hasSize(3);
        assertThat(query.errors("info", false)).hasSize(1);
        var all = query.errors("all", false);
        assertThat(all.get(0).at()).isAfterOrEqualTo(all.get(1).at());
        assertThat(all.get(0).printerName()).isNotBlank();
    }

    @Test
    @DisplayName("用紙補充の後は、集計と一覧にすぐ反映される")
    void reflectsActions() {
        sim.refillPaper("p5");
        assertThat(query.summary().attention()).isEqualTo(1);
        assertThat(query.printers("paper_out", null)).isEmpty();
        assertThat(query.printer("p5").printer().status()).isEqualTo(PrinterStatus.IDLE);
    }
}
