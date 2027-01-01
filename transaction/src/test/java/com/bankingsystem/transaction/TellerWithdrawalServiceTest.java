package com.bankingsystem.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.transaction.client.NotificationClient;
import com.bankingsystem.transaction.dto.AccountDto;
import com.bankingsystem.transaction.dto.CustomerDto;
import com.bankingsystem.transaction.dto.TellerWithdrawalRequest;
import com.bankingsystem.transaction.entity.LedgerAccountKind;
import com.bankingsystem.transaction.entity.LedgerEntry;
import com.bankingsystem.transaction.entity.LedgerEntryKind;
import com.bankingsystem.transaction.entity.LedgerLeg;
import com.bankingsystem.transaction.entity.Transaction;
import com.bankingsystem.transaction.entity.TransactionStatus;
import com.bankingsystem.transaction.entity.TransactionType;
import com.bankingsystem.transaction.entity.TreasuryAccount;
import com.bankingsystem.transaction.exception.ForbiddenOperationException;
import com.bankingsystem.transaction.helper.BankMoney;
import com.bankingsystem.transaction.repository.LedgerEntryRepository;
import com.bankingsystem.transaction.repository.TransactionRepository;
import com.bankingsystem.transaction.service.LedgerService;
import com.bankingsystem.transaction.service.TellerLedger;
import com.bankingsystem.transaction.service.TellerWithdrawalService;

@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class TellerWithdrawalServiceTest {

    private static final Long ACCOUNT = 914L;
    private static final Long CUSTOMER = 9214L;
    private static final String KEY = "teller-withdrawal-key";

    @Autowired
    private TransactionRepository transactions;

    private BankMoney money;
    private LedgerService ledger;
    private TellerWithdrawalService service;

    @BeforeEach
    void wire() {
        CallerContext.set(new AuthenticatedCaller("teller", 9014L, null, "ADMIN"));
        transactions.deleteAll();
        money = mock(BankMoney.class);
        when(money.account(ACCOUNT)).thenReturn(account(new BigDecimal("100.00")));
        when(money.customer(CUSTOMER)).thenReturn(CustomerDto.builder()
                .id(CUSTOMER).firstName("Journey").lastName("Tester").email("journey@example.com").build());
        when(money.debit(eq(ACCOUNT), any())).thenReturn(account(new BigDecimal("75.00")));
        ledger = mock(LedgerService.class);
        when(ledger.post(any(), any(), any(), any(), any(), any()))
                .thenReturn(LedgerEntry.builder().id(91L).entryNumber("LE-91").kind(LedgerEntryKind.WITHDRAWAL).build());
        service = new TellerWithdrawalService(transactions, money, new TellerLedger(transactions, ledger),
                mock(LedgerEntryRepository.class), mock(NotificationClient.class));
    }

    @AfterEach
    void clearCaller() {
        CallerContext.clear();
    }

    @Test
    void postsAWithdrawalAgainstBranchCashAndReturnsTheSamePostingOnRetry() {
        TellerWithdrawalRequest request = request();

        var posted = service.withdraw(request, KEY);
        var duplicate = service.withdraw(request, KEY);

        assertEquals("COMPLETED", posted.getStatus());
        assertEquals("LE-91", posted.getEntryNumber());
        assertEquals(new BigDecimal("75.00"), posted.getBalanceAfter());
        assertEquals("teller", posted.getOperator());
        assertEquals("BR-914", posted.getReference());
        assertEquals(posted.getTransactionId(), duplicate.getTransactionId());
        var history = service.withdrawals(ACCOUNT, 0, 20);
        assertEquals(1, history.content().size());
        assertEquals(posted.getTransactionId(), history.content().get(0).getTransactionId());
        verify(money, times(1)).debit(eq(ACCOUNT), any());
        Transaction row = transactions.findById(Long.valueOf(posted.getTransactionId())).orElseThrow();
        assertEquals(TransactionType.WITHDRAWAL, row.getType());
        assertEquals(TransactionStatus.COMPLETED, row.getStatus());
        assertEquals("teller_withdrawal", row.getDescriptionCode());
        assertEquals("BR-914", row.getSourceReference());
        ArgumentCaptor<LedgerLeg> debit = ArgumentCaptor.forClass(LedgerLeg.class);
        ArgumentCaptor<LedgerLeg> credit = ArgumentCaptor.forClass(LedgerLeg.class);
        verify(ledger).post(eq(LedgerEntryKind.WITHDRAWAL), eq(row.getId()), eq("teller"), isNull(),
                debit.capture(), credit.capture());
        assertEquals(LedgerAccountKind.CUSTOMER, debit.getValue().kind());
        assertEquals(ACCOUNT, debit.getValue().bankAccountId());
        assertEquals(new BigDecimal("25.00"), debit.getValue().amount());
        assertEquals(LedgerAccountKind.TREASURY, credit.getValue().kind());
        assertEquals(TreasuryAccount.CASH_AT_BRANCH, credit.getValue().treasury());
        assertEquals(new BigDecimal("25.00"), credit.getValue().amount());
    }

    @Test
    void aCustomerCannotPostAWithdrawalThroughTheTellerService() {
        CallerContext.set(new AuthenticatedCaller("customer", 7L, CUSTOMER, "CUSTOMER"));

        assertThrows(ForbiddenOperationException.class, () -> service.withdraw(request(), KEY));
    }

    @Test
    void aRefusedDebitLeavesARejectedRowAndFreesTheRetryKey() {
        when(money.debit(eq(ACCOUNT), any()))
                .thenThrow(new IllegalStateException("Insufficient balance"))
                .thenReturn(account(new BigDecimal("75.00")));

        assertThrows(IllegalStateException.class, () -> service.withdraw(request(), KEY));
        List<Transaction> refused = transactions.findAll();
        assertEquals(1, refused.size());
        assertEquals(TransactionStatus.REJECTED, refused.get(0).getStatus());
        assertEquals(null, refused.get(0).getIdempotencyKey());

        var retried = service.withdraw(request(), KEY);

        assertEquals("COMPLETED", retried.getStatus());
        verify(money, times(2)).debit(eq(ACCOUNT), any());
    }

    private TellerWithdrawalRequest request() {
        return TellerWithdrawalRequest.builder()
                .accountId(ACCOUNT)
                .amount(new BigDecimal("25.00"))
                .reference("BR-914")
                .build();
    }

    private AccountDto account(BigDecimal balance) {
        return AccountDto.builder()
                .id(ACCOUNT)
                .customerId(CUSTOMER)
                .accountNumber("202600000914")
                .balance(balance)
                .accountType("CURRENT")
                .active(true)
                .build();
    }
}
