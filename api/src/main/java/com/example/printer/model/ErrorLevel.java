package com.example.printer.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** エラー履歴の重要度 */
public enum ErrorLevel {
    @JsonProperty("error") ERROR,
    @JsonProperty("warning") WARNING,
    @JsonProperty("info") INFO
}
