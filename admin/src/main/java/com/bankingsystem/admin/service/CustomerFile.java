package com.bankingsystem.admin.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.bankingsystem.admin.client.AccountAdminClient;
import com.bankingsystem.admin.client.CardClient;
import com.bankingsystem.admin.client.CustomerAdminClient;
import com.bankingsystem.admin.client.LoanAdminClient;
import com.bankingsystem.admin.client.TransactionClient;
import com.bankingsystem.admin.dto.AccountView;
import com.bankingsystem.admin.dto.CardView;
import com.bankingsystem.admin.dto.CustomerView;
import com.bankingsystem.admin.dto.LoanView;
import com.bankingsystem.admin.dto.TransactionView;
import com.bankingsystem.contract.ApiResponse;

import lombok.RequiredArgsConstructor;

/**
 * Everything the bank knows about one customer, gathered when the admin asks for it: the profile,
 * the accounts, the cards (masked, never the full number), the loans and the last few movements on
 * each account. Nothing secret is in here: no password, no PIN, no full card number.
 */
@Service
@RequiredArgsConstructor
public class CustomerFile {

    private static final int RECENT_MOVEMENTS_PER_ACCOUNT = 5;

    private final CustomerAdminClient customerAdminClient;
    private final AccountAdminClient accountAdminClient;
    private final CardClient cardClient;
    private final LoanAdminClient loanAdminClient;
    private final TransactionClient transactionClient;

    public record File(CustomerView customer, List<AccountView> accounts, List<CardView> cards,
            List<LoanView> loans, List<TransactionView> recentActivity) {
    }

    public File of(Long customerId) {
        AdminGate.require();
        CustomerView customer = data(customerAdminClient.find(customerId));
        List<AccountView> accounts = data(accountAdminClient.accountsOfCustomer(customerId));
        List<LoanView> loans = data(loanAdminClient.ofCustomer(customerId));

        List<CardView> cards = new ArrayList<>();
        List<TransactionView> recent = new ArrayList<>();
        for (AccountView account : accounts) {
            for (CardView card : data(cardClient.cardsOfAccount(account.id()))) {
                cards.add(masked(card));
            }
            recent.addAll(data(transactionClient.recent(account.id(), 0, RECENT_MOVEMENTS_PER_ACCOUNT)).content());
        }
        return new File(customer, accounts, cards, loans, recent);
    }

    /** The last four digits are all an administrator may see of a card number. */
    private CardView masked(CardView card) {
        String lastFour = card.cardNumber() == null || card.cardNumber().length() < 4
                ? ""
                : card.cardNumber().substring(card.cardNumber().length() - 4);
        return new CardView(card.id(), "**** **** **** " + lastFour, card.cardHolderName(), card.expiryDate(),
                card.cardNetwork(), card.cardType(), card.status(), card.accountId(), card.spendingLimit());
    }

    private <T> T data(ApiResponse<T> response) {
        if (response == null || !response.isSuccess() || response.getData() == null) {
            throw new IllegalStateException("A service answered without the data the file needs");
        }
        return response.getData();
    }
}
