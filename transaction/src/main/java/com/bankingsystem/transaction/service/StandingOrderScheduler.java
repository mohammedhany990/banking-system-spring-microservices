package com.bankingsystem.transaction.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class StandingOrderScheduler {

    private final PaymentExtrasService paymentExtrasService;

    @Scheduled(cron = "0 0 * * * *")
    public void runDueStandingOrders() {
        int executed = paymentExtrasService.executeDueStandingOrders();
        if (executed > 0) {
            log.info("Executed {} standing orders", executed);
        }
    }
}
