package com.bankingsystem.loan.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class LoanOverdueScheduler {

    private final LoanService loanService;

    @Scheduled(cron = "${banking.loan.overdue-cron:0 15 1 * * *}")
    public void sweepOverdueLoans() {
        int changed = loanService.markOverdueLoans();
        if (changed > 0) {
            log.info("Loan statuses updated from their installments: {}", changed);
        }
    }
}
