package com.bankingsystem.transaction.statement;

import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.bankingsystem.transaction.dto.AccountStatementResponse;

/** Prints a statement that the service already built, stamped with the time at the bank. */
@Service
public class StatementPdfService {

    private final ZoneId bankZone;

    public StatementPdfService(@Value("${banking.bank-zone:Africa/Cairo}") String bankZone) {
        this.bankZone = ZoneId.of(bankZone);
    }

    public byte[] render(AccountStatementResponse statement, String customerName, StatementLanguage language) {
        StatementPdfData data = new StatementPdfData(
                customerName,
                statement.getAccountNumber(),
                statement.getFrom(),
                statement.getTo(),
                statement.getOpeningBalance(),
                statement.getClosingBalance(),
                statement.getTotalRows(),
                statement.getRows(),
                LocalDateTime.now(bankZone),
                language);
        return new StatementPdfRenderer(language).render(data);
    }
}
