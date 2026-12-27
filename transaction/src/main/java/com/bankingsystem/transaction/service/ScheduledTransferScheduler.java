package com.bankingsystem.transaction.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Sends the transfers that are due, once a minute. */
@Component
@RequiredArgsConstructor
@Slf4j
public class ScheduledTransferScheduler {

    private final ScheduledTransferService scheduledTransferService;

    @Scheduled(cron = "0 * * * * *")
    public void runDueTransfers() {
        int executed = scheduledTransferService.executeDue();
        if (executed > 0) {
            log.info("Sent {} scheduled transfers", executed);
        }
    }
}
