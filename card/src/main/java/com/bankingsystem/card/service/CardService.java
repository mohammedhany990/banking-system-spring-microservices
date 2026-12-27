package com.bankingsystem.card.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.card.client.AccountClient;
import com.bankingsystem.card.client.CustomerClient;
import com.bankingsystem.card.client.NotificationClient;
import com.bankingsystem.card.client.TransactionClient;
import com.bankingsystem.card.dto.AccountDto;
import com.bankingsystem.card.dto.CardRequestDto;
import com.bankingsystem.card.dto.CardResponse;
import com.bankingsystem.card.dto.CreateNotificationDto;
import com.bankingsystem.card.dto.TransactionResponse;
import com.bankingsystem.card.dto.transactions.CustomerDto;
import com.bankingsystem.card.dto.transactions.DepositRequest;
import com.bankingsystem.card.dto.transactions.WithdrawRequest;
import com.bankingsystem.card.entity.Card;
import com.bankingsystem.card.entity.CardStatus;
import com.bankingsystem.card.exception.AccountNotFoundException;
import com.bankingsystem.card.exception.CardExpiredException;
import com.bankingsystem.card.exception.CardNotActiveException;
import com.bankingsystem.card.exception.CardNotFoundException;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.card.helper.CallerIdentity;
import com.bankingsystem.card.helper.CardMapper;
import com.bankingsystem.card.issuing.CardNumberGenerator;
import com.bankingsystem.card.repository.CardRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class CardService {

    private final CardRepository cardRepository;
    private final AccountClient accountClient;
    private final CustomerClient customerClient;
    private final CardMapper cardMapper;
    private final TransactionClient transactionClient;
    private final NotificationClient notificationClient;

    public CardResponse createCard(CardRequestDto cardRequestDto) {
        AccountDto bankAccount = getAccountOrThrow(cardRequestDto.getAccountId());
        CallerIdentity.requireOwnership(bankAccount.getCustomerId());
        CustomerDto customer = getCustomerOrThrow(bankAccount.getCustomerId());

        Card card = CardNumberGenerator.issue(
                cardRequestDto.getAccountId(),
                cardRequestDto.getCardType(),
                cardRequestDto.getCardNetwork(),
                customer.getFirstName() + " " + customer.getLastName());

        Card savedCard = cardRepository.save(card);
        notify(customer, "New Card Created",
                "Dear " + customer.getFirstName() + ", your new card ending in " + last4(savedCard.getCardNumber())
                        + " has been successfully created.");
        return masked(savedCard);
    }

    public CardResponse getCardById(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        return masked(card);
    }

    public List<CardResponse> getCardsByAccountId(Long accountId) {
        AccountDto account = getAccountOrThrow(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        return cardRepository.findByAccountId(accountId).stream().map(this::masked).toList();
    }

    public void deactivateCard(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        card.setStatus(CardStatus.INACTIVE);
        cardRepository.save(card);
        notifyCardOwner(card, "Card Deactivated",
                "your card ending in " + last4(card.getCardNumber()) + " has been deactivated.");
    }

    public void blockCard(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        card.setStatus(CardStatus.BLOCKED);
        cardRepository.save(card);
        notifyCardOwner(card, "Card Blocked",
                "your card ending in " + last4(card.getCardNumber()) + " has been blocked.");
    }

    public CardResponse freezeCard(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        if (card.getStatus() != CardStatus.ACTIVE) {
            throw new CardNotActiveException("Only an active card can be frozen.");
        }
        card.setStatus(CardStatus.FROZEN);
        Card saved = cardRepository.save(card);
        notifyCardOwner(card, "Card Frozen",
                "your card ending in " + last4(card.getCardNumber()) + " has been frozen. You can unfreeze it anytime.");
        return masked(saved);
    }

    public CardResponse unfreezeCard(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        if (card.getStatus() != CardStatus.FROZEN) {
            throw new CardNotActiveException("Only a frozen card can be unfrozen.");
        }
        card.setStatus(CardStatus.ACTIVE);
        Card saved = cardRepository.save(card);
        notifyCardOwner(card, "Card Unfrozen",
                "your card ending in " + last4(card.getCardNumber()) + " is active again.");
        return masked(saved);
    }

    public CardResponse setSpendingLimit(Long cardId, BigDecimal spendingLimit) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        if (spendingLimit != null && spendingLimit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Spending limit must be positive, or empty to remove it.");
        }
        card.setSpendingLimit(spendingLimit);
        Card saved = cardRepository.save(card);
        return masked(saved);
    }

    public void deleteCard(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        cardRepository.delete(card);
        notifyCardOwner(card, "Card Deleted",
                "your card ending in " + last4(card.getCardNumber()) + " has been deleted successfully.");
    }

    public CardResponse updateCardStatus(Long cardId, String status) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        CardStatus newStatus;
        try {
            newStatus = CardStatus.valueOf(status.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid card status: " + status);
        }
        card.setStatus(newStatus);
        Card updatedCard = cardRepository.save(card);
        notifyCardOwner(card, "Card Status Updated", "your card status has been updated to " + newStatus + ".");
        return masked(updatedCard);
    }

    public CardResponse regenerateCard(Long oldCardId) {
        Card oldCard = findOrThrow(oldCardId);
        requireCardOwnership(oldCard);

        Card newCard = CardNumberGenerator.issue(
                oldCard.getAccountId(),
                oldCard.getCardType(),
                oldCard.getCardNetwork(),
                oldCard.getCardHolderName());

        Card savedNewCard = cardRepository.save(newCard);
        oldCard.setStatus(CardStatus.INACTIVE);
        cardRepository.save(oldCard);

        notifyCardOwner(oldCard, "Card Regenerated",
                "your card ending in " + last4(oldCard.getCardNumber())
                        + " has been replaced with a new card ending in " + last4(savedNewCard.getCardNumber())
                        + ". The old card is now inactive.");
        return masked(savedNewCard);
    }

    public boolean isCardExpired(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        LocalDate today = LocalDate.now();
        return card.getExpiryDate() != null
                && (card.getExpiryDate().isBefore(today) || card.getExpiryDate().isEqual(today));
    }

    public TransactionResponse withdrawUsingCard(Long cardId, WithdrawRequest request) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        requireUsable(card, cardId);

        BigDecimal amount = request.getAmount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Withdrawal amount must be greater than zero.");
        }
        if (card.getSpendingLimit() != null && amount.compareTo(card.getSpendingLimit()) > 0) {
            throw new IllegalArgumentException(
                    "Amount exceeds this card's spending limit of " + card.getSpendingLimit() + ".");
        }

        ApiResponse<TransactionResponse> withdrawResponse = transactionClient.withdraw(request);
        if (withdrawResponse == null || !withdrawResponse.isSuccess()) {
            throw new IllegalStateException(
                    withdrawResponse != null && withdrawResponse.getMessage() != null
                            ? withdrawResponse.getMessage()
                            : "Failed to withdraw amount.");
        }
        return withdrawResponse.getData();
    }

    public TransactionResponse depositUsingCard(Long cardId, DepositRequest request) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        requireUsable(card, cardId);

        BigDecimal amount = request.getAmount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Deposit amount must be greater than zero.");
        }

        ApiResponse<TransactionResponse> depositResponse = transactionClient.deposit(request);
        if (depositResponse == null || !depositResponse.isSuccess()) {
            throw new IllegalStateException("Failed to deposit amount.");
        }
        return depositResponse.getData();
    }

    private void requireUsable(Card card, Long cardId) {
        if (card.getStatus() != CardStatus.ACTIVE) {
            throw new CardNotActiveException("Card with ID " + cardId + " is not active.");
        }
        if (card.getExpiryDate() != null && card.getExpiryDate().isBefore(LocalDate.now())) {
            throw new CardExpiredException("Card with ID " + cardId + " is expired.");
        }
    }

    private Card findOrThrow(Long cardId) {
        return cardRepository.findById(cardId)
                .orElseThrow(() -> new CardNotFoundException("Card with ID " + cardId + " not found."));
    }

    private void requireCardOwnership(Card card) {
        CallerIdentity.requireOwnership(getAccountOrThrow(card.getAccountId()).getCustomerId());
    }

    private AccountDto getAccountOrThrow(Long accountId) {
        ApiResponse<AccountDto> response = accountClient.getAccountById(accountId);
        if (response == null || response.getData() == null) {
            throw new AccountNotFoundException("Bank account with ID " + accountId + " not found.");
        }
        return response.getData();
    }

    private CustomerDto getCustomerOrThrow(Long customerId) {
        ApiResponse<CustomerDto> response = customerClient.getCustomerById(customerId);
        if (response == null || response.getData() == null) {
            throw new AccountNotFoundException("Customer with ID " + customerId + " not found.");
        }
        return response.getData();
    }

    private void notifyCardOwner(Card card, String title, String messageTail) {
        try {
            CustomerDto customer = getCustomerOrThrow(getAccountOrThrow(card.getAccountId()).getCustomerId());
            notify(customer, title, "Dear " + customer.getFirstName() + ", " + messageTail);
        } catch (Exception e) {
            log.error("Failed to notify card owner for card id {}", card.getId(), e);
        }
    }

    private void notify(CustomerDto customer, String title, String message) {
        try {
            notificationClient.createNotification(CreateNotificationDto.builder()
                    .customerId(customer.getId())
                    .customerEmail(customer.getEmail())
                    .title(title)
                    .type("CARD")
                    .message(message)
                    .build());
        } catch (Exception e) {
            log.error("Failed to send notification for customer id {}", customer.getId(), e);
        }
    }

    private CardResponse masked(Card card) {
        CardResponse response = cardMapper.toCardResponse(card);
        response.setCardNumber("**** **** **** " + last4(card.getCardNumber()));
        return response;
    }

    private String last4(String cardNumber) {
        if (cardNumber == null || cardNumber.length() < 4) {
            return "****";
        }
        return cardNumber.substring(cardNumber.length() - 4);
    }
}
