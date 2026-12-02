package com.example.printer.service;

import com.example.printer.model.ErrorLevel;
import com.example.printer.model.ErrorLog;
import com.example.printer.model.JobStatus;
import com.example.printer.model.PrintJob;
import com.example.printer.model.Printer;
import com.example.printer.model.PrinterStatus;
import com.example.printer.model.Toner;

import java.time.Instant;
import java.util.List;

/**
 * 架空の会社「ミナト商事株式会社」のプリンターの初期データ。
 * 実在の会社・製品・システムとは関係ありません。
 */
final class MockData {

    private MockData() {
    }

    private static Instant minutesAgo(long m) {
        return Instant.now().minusSeconds(m * 60);
    }

    private static Printer printer(String id, String name, String model, String location, String ip,
                                   boolean color, PrinterStatus status, Toner toner, int paper, int capacity) {
        return new Printer(id, name, model, location, ip, color, status, toner, paper, capacity);
    }

    static List<Printer> printers() {
        return List.of(
                printer("p1", "総務部 複合機", "LX-5200C", "本社 3F 総務部", "192.168.10.21", true,
                        PrinterStatus.PRINTING, new Toner(72, 64, 58, 80), 420, 500),
                printer("p2", "営業部 複合機", "LX-5200C", "本社 4F 営業部", "192.168.10.22", true,
                        PrinterStatus.PRINTING, new Toner(18, 41, 12, 55), 160, 500),
                printer("p3", "経理部 モノクロ", "LX-3100M", "本社 3F 経理部", "192.168.10.23", false,
                        PrinterStatus.IDLE, new Toner(46, 0, 0, 0), 380, 500),
                printer("p4", "開発部 複合機", "LX-5200C", "本社 5F 開発部", "192.168.10.24", true,
                        PrinterStatus.ERROR, new Toner(88, 90, 85, 92), 300, 500),
                printer("p5", "受付 プリンター", "LX-1200C", "本社 1F 受付", "192.168.10.25", true,
                        PrinterStatus.PAPER_OUT, new Toner(60, 33, 47, 9), 0, 250),
                printer("p6", "会議室A プリンター", "LX-1200C", "本社 2F 会議室A", "192.168.10.26", true,
                        PrinterStatus.IDLE, new Toner(95, 97, 96, 98), 240, 250),
                printer("p7", "倉庫 ラベル用", "LX-3100M", "物流センター 1F", "192.168.20.11", false,
                        PrinterStatus.OFFLINE, new Toner(30, 0, 0, 0), 450, 500),
                printer("p8", "物流事務所 複合機", "LX-5200C", "物流センター 2F", "192.168.20.12", true,
                        PrinterStatus.PRINTING, new Toner(55, 70, 66, 61), 90, 500));
    }

    private static PrintJob job(String id, String printerId, String doc, String owner, int pages, int printed,
                                JobStatus status, long submittedMin, Long finishedMin) {
        return new PrintJob(id, printerId, doc, owner, pages, printed, status, minutesAgo(submittedMin),
                finishedMin == null ? null : minutesAgo(finishedMin));
    }

    static List<PrintJob> jobs() {
        JobStatus p = JobStatus.PRINTING;
        JobStatus w = JobStatus.WAITING;
        JobStatus d = JobStatus.DONE;
        return List.of(
                job("j101", "p1", "月次報告書_11月.pdf", "佐藤", 24, 9, p, 3, null),
                job("j102", "p1", "会議資料_定例.pptx", "鈴木", 12, 0, w, 2, null),
                job("j103", "p1", "備品発注書.xlsx", "高橋", 2, 0, w, 1, null),
                job("j201", "p2", "提案書_A社様.pdf", "田中", 40, 31, p, 6, null),
                job("j202", "p2", "見積書_B社様.pdf", "伊藤", 3, 0, w, 4, null),
                job("j203", "p2", "商品カタログ_冬.pdf", "渡辺", 60, 0, w, 2, null),
                job("j204", "p2", "訪問予定表.xlsx", "田中", 1, 0, w, 1, null),
                job("j401", "p4", "設計書_v2.docx", "山本", 35, 14, p, 12, null),
                job("j402", "p4", "テスト仕様書.xlsx", "中村", 18, 0, w, 10, null),
                job("j501", "p5", "来客名簿.pdf", "小林", 4, 0, w, 8, null),
                job("j801", "p8", "出荷伝票_午後便.pdf", "加藤", 30, 4, p, 2, null),
                job("j802", "p8", "在庫一覧.xlsx", "吉田", 8, 0, w, 1, null),
                job("j301", "p3", "請求書_10月分.pdf", "山田", 15, 15, d, 45, 43L),
                job("j601", "p6", "会議アジェンダ.docx", "佐々木", 6, 6, d, 70, 69L));
    }

    private static ErrorLog error(String id, String printerId, long min, ErrorLevel level, String code,
                                  String message, boolean resolved) {
        return new ErrorLog(id, printerId, minutesAgo(min), level, code, message, resolved);
    }

    static List<ErrorLog> errors() {
        return List.of(
                error("e1", "p4", 11, ErrorLevel.ERROR, "E-101", "紙詰まりが発生しました（トレイ2付近）", false),
                error("e2", "p5", 8, ErrorLevel.ERROR, "E-201", "用紙がなくなりました", false),
                error("e3", "p7", 35, ErrorLevel.ERROR, "E-401", "ネットワークに接続できません", false),
                error("e4", "p2", 50, ErrorLevel.WARNING, "W-301", "マゼンタのトナー残量が少なくなっています", false),
                error("e5", "p5", 90, ErrorLevel.WARNING, "W-301", "イエローのトナー残量が少なくなっています", false),
                error("e6", "p1", 180, ErrorLevel.ERROR, "E-101", "紙詰まりが発生しました（手差しトレイ）", true),
                error("e7", "p3", 240, ErrorLevel.INFO, "I-001", "トナー（ブラック）が交換されました", true));
    }
}
