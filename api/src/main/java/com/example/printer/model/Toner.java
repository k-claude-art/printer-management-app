package com.example.printer.model;

/** トナー残量（%） */
public record Toner(double black, double cyan, double magenta, double yellow) {

    public double get(TonerColor c) {
        return switch (c) {
            case BLACK -> black;
            case CYAN -> cyan;
            case MAGENTA -> magenta;
            case YELLOW -> yellow;
        };
    }

    public Toner with(TonerColor c, double value) {
        return switch (c) {
            case BLACK -> new Toner(value, cyan, magenta, yellow);
            case CYAN -> new Toner(black, value, magenta, yellow);
            case MAGENTA -> new Toner(black, cyan, value, yellow);
            case YELLOW -> new Toner(black, cyan, magenta, value);
        };
    }
}
