package com.example.printer.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 一定間隔でシミュレーションを1単位進める */
@Component
public class SimulationScheduler {

    private final PrinterSimulator simulator;

    public SimulationScheduler(PrinterSimulator simulator) {
        this.simulator = simulator;
    }

    @Scheduled(fixedRateString = "${printer.simulation.interval-ms:1500}")
    public void run() {
        simulator.tickIfRunning();
    }
}
