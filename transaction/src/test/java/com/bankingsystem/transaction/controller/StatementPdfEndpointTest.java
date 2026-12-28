package com.bankingsystem.transaction.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.bankingsystem.transaction.service.TransactionService;
import com.bankingsystem.transaction.service.TransferConfirmationService;
import com.bankingsystem.transaction.service.TransferHistoryService;
import com.bankingsystem.transaction.service.UpcomingPaymentService;
import com.bankingsystem.transaction.statement.StatementLanguage;

class StatementPdfEndpointTest {

    private final TransactionService transactionService = mock(TransactionService.class);

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TransactionController(
            transactionService,
            mock(TransferHistoryService.class),
            mock(TransferConfirmationService.class),
            mock(UpcomingPaymentService.class))).build();

    @Test
    void answersWithTheStatementAsAnAttachment() throws Exception {
        byte[] pdf = "%PDF-1.4 a statement".getBytes(StandardCharsets.US_ASCII);
        when(transactionService.getAccountStatementPdf(eq(7L), any(), any(), eq(StatementLanguage.EN)))
                .thenReturn(pdf);

        mvc.perform(get("/api/v1/transactions/account/7/statement.pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=statement-7.pdf"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().bytes(pdf));
    }

    @Test
    void printsInTheLanguageTheCustomerIsReading() throws Exception {
        byte[] pdf = "%PDF-1.4 statement".getBytes(StandardCharsets.US_ASCII);
        when(transactionService.getAccountStatementPdf(eq(7L), any(), any(), eq(StatementLanguage.AR)))
                .thenReturn(pdf);

        mvc.perform(get("/api/v1/transactions/account/7/statement.pdf")
                        .header("Accept-Language", "ar-EG,ar;q=0.9,en;q=0.5"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(pdf));
    }

    @Test
    void anExplicitLanguageWins() throws Exception {
        byte[] pdf = "%PDF-1.4".getBytes(StandardCharsets.US_ASCII);
        when(transactionService.getAccountStatementPdf(eq(7L), any(), any(), eq(StatementLanguage.AR)))
                .thenReturn(pdf);

        mvc.perform(get("/api/v1/transactions/account/7/statement.pdf")
                        .param("lang", "ar")
                        .header("Accept-Language", "en-GB"))
                .andExpect(status().isOk());

        verify(transactionService).getAccountStatementPdf(eq(7L), any(), any(), eq(StatementLanguage.AR));
    }

    @Test
    void passesThePeriodThrough() throws Exception {
        when(transactionService.getAccountStatementPdf(eq(7L), any(), any(), eq(StatementLanguage.EN)))
                .thenReturn(new byte[] {1});

        mvc.perform(get("/api/v1/transactions/account/7/statement.pdf")
                        .param("from", "2026-12-01T00:00:00")
                        .param("to", "2026-12-28T23:59:59"))
                .andExpect(status().isOk());

        verify(transactionService).getAccountStatementPdf(eq(7L),
                eq(LocalDateTime.of(2026, 12, 1, 0, 0)),
                eq(LocalDateTime.of(2026, 12, 28, 23, 59, 59)),
                eq(StatementLanguage.EN));
    }
}
