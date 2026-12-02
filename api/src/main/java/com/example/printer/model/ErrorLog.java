package com.example.printer.model;

import java.time.Instant;

/** エラー履歴 */
public record ErrorLog(
        String id,
        String printerId,
        Instant at,
        ErrorLevel level,
        String code,
        String message,
        boolean resolved) {

    public ErrorLog resolve() {
        return new ErrorLog(id, printerId, at, level, code, message, true);
    }
}
