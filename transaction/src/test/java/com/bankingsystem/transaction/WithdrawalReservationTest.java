package com.bankingsystem.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCallToken;
import com.bankingsystem.transaction.client.AccountClient;
import com.bankingsystem.transaction.client.CustomerClient;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.AmountRequest;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.dto.WithdrawRequest;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.service.LedgerService;
import com.bankingsystem.transaction.statement.StatementPdfService;
import com.bankingsystem.transaction.service.TransactionReservation;
import com.bankingsystem.transaction.service.TransactionService;
import com.bankingsystem.transaction.service.TransferConfirmationService;
import com.bankingsystem.transaction.service.TransferLimitService;

/**
 * The row that carries the key is committed before the account service is asked for the money.
 *
 * This is the ordering the whole idempotency guarantee rests on: a row saved inside the caller's
 * own transaction is invisible to the next request until that transaction ends, which is after the
 * debit, so two copies of one withdrawal would both find nothing, both debit, and only one could
 * write its record. The check here asks the database, from outside the writing transaction, what
 * it can see at the moment the debit is called.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class WithdrawalReservationTest {

    private static final Long ACCOUNT = 813L;
    private static final Long CUSTOMER = 9203L;
    private static final String KEY = "reserved-before-the-money-moves";

    @Autowired
    private TransactionRepository transactions;

    @Autowired
    private JdbcTemplate jdbc;

    private AccountClient accounts;
    private TransactionService service;
    private String statusWhenTheMoneyWasAsked;

    @BeforeEach
    void wire() {
        CallerContext.set(new AuthenticatedCaller("journey", 9001L, CUSTOMER, "CUSTOMER"));
        transactions.deleteAll();
        accounts = mock(AccountClient.class);
        when(accounts.getAccountById(ACCOUNT)).thenReturn(ok(account()));
        when(accounts.debit(eq(ACCOUNT), any(AmountRequest.class))).thenAnswer(invocation -> {
            statusWhenTheMoneyWasAsked = jdbc.queryForObject(
                    "select status from transactions where idempotency_key = ?", String.class, KEY);
            return ok(account());
        });
        CustomerClient customers = mock(CustomerClient.class);
        when(customers.getCustomerById(CUSTOMER)).thenReturn(ok(CustomerDto.builder()
                .id(CUSTOMER).firstName("Journey").lastName("Tester").email("journey@example.com").build()));
        service = new TransactionService(transactions, accounts, customers, mock(NotificationClient.class),
                mock(TransferLimitService.class), mock(TransferConfirmationService.class),
                mock(StatementPdfService.class), mock(LedgerService.class),
                new InternalCallToken("a".repeat(40)), new TransactionReservation(transactions));
    }

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void theRowThatCarriesTheKeyIsCommittedBeforeTheMoneyIsAskedFor() {
        service.withdraw(WithdrawRequest.builder()
                .accountId(ACCOUNT)
                .amount(new BigDecimal("10.00"))
                .description("Cash at the branch")
                .build(), KEY);

        assertEquals("PENDING", statusWhenTheMoneyWasAsked,
                "the row was not visible in its own committed state when the debit was called");
    }

    private AccountDto account() {
        return AccountDto.builder()
                .id(ACCOUNT)
                .customerId(CUSTOMER)
                .accountNumber("202600000813")
                .balance(new BigDecimal("100.00"))
                .accountType("CURRENT")
                .active(true)
                .build();
    }

    private <T> ApiResponse<T> ok(T data) {
        return ApiResponse.<T>builder().success(true).data(data).build();
    }
}
