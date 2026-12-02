package com.example.printer.model;

import java.util.Arrays;
import java.util.Optional;

/** トナーの色 */
public enum TonerColor {
    BLACK("black", "ブラック"),
    CYAN("cyan", "シアン"),
    MAGENTA("magenta", "マゼンタ"),
    YELLOW("yellow", "イエロー");

    private final String key;
    private final String label;

    TonerColor(String key, String label) {
        this.key = key;
        this.label = label;
    }

    public String key() { return key; }

    public String label() { return label; }

    /** URL の "black" などから色を探す */
    public static Optional<TonerColor> fromKey(String key) {
        return Arrays.stream(values()).filter(c -> c.key.equals(key)).findFirst();
    }
}
