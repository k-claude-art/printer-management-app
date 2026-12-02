package com.example.printer.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 印刷ジョブの状態 */
public enum JobStatus {
    @JsonProperty("printing") PRINTING,
    @JsonProperty("waiting") WAITING,
    @JsonProperty("done") DONE,
    @JsonProperty("canceled") CANCELED
}
