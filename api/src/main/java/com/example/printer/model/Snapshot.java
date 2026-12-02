package com.example.printer.model;

import java.time.Instant;
import java.util.List;

/**
 * ある瞬間の全データのコピー（内部用。API では返さない）。
 * PrinterQueryService が画面ごとのレスポンスを組み立てるときに使う。
 */
public record Snapshot(
        List<Printer> printers,
        List<PrintJob> jobs,
        List<ErrorLog> errors,
        boolean running,
        Instant serverTime) {
}
