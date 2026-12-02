package com.example.printer.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 公開デモのデータを定期的に初期状態へ戻す。
 * データは全員で共有しているため、誰かがプリンターを全部削除しても、次の人が困らないようにする。
 * 間隔は printer.demo.reset-cron で変えられる。"-" を指定すると無効になる。
 */
@Component
public class DemoResetScheduler {

    private static final Logger log = LoggerFactory.getLogger(DemoResetScheduler.class);

    private final PrinterSimulator simulator;

    public DemoResetScheduler(PrinterSimulator simulator) {
        this.simulator = simulator;
    }

    @Scheduled(cron = "${printer.demo.reset-cron:0 */30 * * * *}")
    public void run() {
        simulator.reset();
        log.info("デモのデータを初期状態に戻しました");
    }
}
