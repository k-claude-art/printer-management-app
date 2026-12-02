package com.example.printer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.function.DoubleSupplier;

@SpringBootApplication
@EnableScheduling
public class PrinterApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(PrinterApiApplication.class, args);
    }

    /** シミュレーションで使う乱数（テストでは固定値に差し替える） */
    @Bean
    DoubleSupplier simulationRandom() {
        return Math::random;
    }
}
