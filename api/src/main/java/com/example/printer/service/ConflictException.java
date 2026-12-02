package com.example.printer.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** 今の状態ではその操作ができない（HTTP 409）。例：同じ IP の登録、印刷中のプリンターの削除 */
@ResponseStatus(HttpStatus.CONFLICT)
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
