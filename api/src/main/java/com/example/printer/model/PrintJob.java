package com.example.printer.model;

import java.time.Instant;

/** 印刷ジョブ */
public record PrintJob(
        String id,
        String printerId,
        String document,
        String owner,
        int pages,
        int printed,
        JobStatus status,
        Instant submittedAt,
        Instant finishedAt) {

    public PrintJob withStatus(JobStatus s) {
        return new PrintJob(id, printerId, document, owner, pages, printed, s, submittedAt, finishedAt);
    }

    public PrintJob withPrinted(int p) {
        return new PrintJob(id, printerId, document, owner, pages, p, status, submittedAt, finishedAt);
    }

    public PrintJob finish(JobStatus s, Instant at) {
        return new PrintJob(id, printerId, document, owner, pages, printed, s, submittedAt, at);
    }

    public boolean isActive() {
        return status == JobStatus.PRINTING || status == JobStatus.WAITING;
    }
}
