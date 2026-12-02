package com.example.printer.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** プリンターの状態 */
public enum PrinterStatus {
    @JsonProperty("printing") PRINTING,
    @JsonProperty("idle") IDLE,
    @JsonProperty("error") ERROR,
    @JsonProperty("paper_out") PAPER_OUT,
    /** どれか1色でもトナーが0%になり、印刷できない */
    @JsonProperty("toner_out") TONER_OUT,
    @JsonProperty("offline") OFFLINE
}
