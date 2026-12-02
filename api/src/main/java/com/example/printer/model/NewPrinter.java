package com.example.printer.model;

/**
 * プリンターを登録するときの入力（POST /api/printers のリクエスト本文）。
 * ID・状態・残量はサーバー側で決める。
 */
public record NewPrinter(
        String name,
        String model,
        String location,
        String ip,
        boolean color,
        int paperCapacity) {
}
