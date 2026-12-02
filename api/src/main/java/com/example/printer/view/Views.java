package com.example.printer.view;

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
 * API が返す JSON の形（画面ごとに必要な項目だけを持つ）。
 * 内部のモデルをそのまま返さず、画面の用途に合わせて形を決めている。
 */
public final class Views {

    private Views() {
    }

    /** サイドバー・ダッシュボード上部の集計（GET /api/summary） */
    public record Summary(
            int totalPrinters,
            int printing,
            int idle,
            int attention,
            int offline,
            int printingJobs,
            int waitingJobs,
            int lowToner,
            int unresolvedErrors,
            boolean running) {
    }

    /** 一覧カードに出す印刷中ジョブの進み具合 */
    public record CurrentJob(String id, String document, int pages, int printed) {
        public static CurrentJob of(PrintJob j) {
            return j == null ? null : new CurrentJob(j.id(), j.document(), j.pages(), j.printed());
        }
    }

    /** ダッシュボードの1枚のカード（GET /api/printers） */
    public record PrinterListItem(
            String id,
            String name,
            String location,
            boolean color,
            PrinterStatus status,
            Toner toner,
            int paper,
            int paperCapacity,
            CurrentJob currentJob,
            int waitingJobs) {
    }

    /** プリンター詳細画面（GET /api/printers/{id}） */
    public record PrinterDetail(
            Printer printer,
            /** 印刷中 → 順番待ちの順 */
            List<PrintJob> queue,
            /** 最近の完了・キャンセル（新しい順、最大5件） */
            List<PrintJob> recent,
            /** このプリンターのエラー履歴（新しい順） */
            List<ErrorLog> errors) {
    }

    /** 印刷ジョブ一覧の1行（GET /api/jobs）。プリンター名を付けて返す */
    public record JobView(
            String id,
            String printerId,
            String printerName,
            String document,
            String owner,
            int pages,
            int printed,
            JobStatus status,
            Instant submittedAt,
            Instant finishedAt) {
        public static JobView of(PrintJob j, String printerName) {
            return new JobView(j.id(), j.printerId(), printerName, j.document(), j.owner(), j.pages(),
                    j.printed(), j.status(), j.submittedAt(), j.finishedAt());
        }
    }

    /** エラー履歴一覧の1行（GET /api/errors）。プリンター名を付けて返す */
    public record ErrorView(
            String id,
            String printerId,
            String printerName,
            Instant at,
            ErrorLevel level,
            String code,
            String message,
            boolean resolved) {
        public static ErrorView of(ErrorLog e, String printerName) {
            return new ErrorView(e.id(), e.printerId(), printerName, e.at(), e.level(), e.code(), e.message(),
                    e.resolved());
        }
    }
}
