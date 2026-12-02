package com.example.printer.model;

import java.util.List;

/** プリンター。値を変えるときは with〜 で新しいインスタンスを作る。 */
public record Printer(
        String id,
        String name,
        String model,
        String location,
        String ip,
        boolean color,
        PrinterStatus status,
        Toner toner,
        int paper,
        int paperCapacity) {

    /** トナー残量がこの値（%）未満なら「残量少」 */
    public static final double TONER_LOW = 15;

    public Printer withStatus(PrinterStatus s) {
        return new Printer(id, name, model, location, ip, color, s, toner, paper, paperCapacity);
    }

    public Printer withToner(Toner t) {
        return new Printer(id, name, model, location, ip, color, status, t, paper, paperCapacity);
    }

    public Printer withPaper(int p) {
        return new Printer(id, name, model, location, ip, color, status, toner, p, paperCapacity);
    }

    /** このプリンターが使うトナーの色（モノクロは黒のみ） */
    public List<TonerColor> tonerColors() {
        return color ? List.of(TonerColor.values()) : List.of(TonerColor.BLACK);
    }

    /** 残量少のトナー色 */
    public List<TonerColor> lowToners() {
        return tonerColors().stream().filter(c -> toner.get(c) < TONER_LOW).toList();
    }

    /** 空（0%）のトナー色。1色でもあれば印刷できない */
    public List<TonerColor> emptyToners() {
        return tonerColors().stream().filter(c -> toner.get(c) <= 0).toList();
    }
}
