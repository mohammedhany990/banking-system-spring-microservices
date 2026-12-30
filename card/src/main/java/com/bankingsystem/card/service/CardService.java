package com.bankingsystem.card.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.card.client.AccountClient;
import feign.FeignException;
import com.bankingsystem.contract.MoneyText;
import com.bankingsystem.card.client.CustomerClient;
import com.bankingsystem.card.client.NotificationClient;
import com.bankingsystem.card.client.TransactionClient;
import com.bankingsystem.card.dto.AccountDto;
import com.bankingsystem.card.dto.AuthorisationRequest;
import com.bankingsystem.card.dto.CardAuthorisationDto;
import com.bankingsystem.card.dto.CardDto;
import com.bankingsystem.card.dto.CardLimitsRequest;
import com.bankingsystem.card.dto.CreateCardRequest;
import com.bankingsystem.card.dto.CreateNotificationDto;
import com.bankingsystem.card.dto.PinChangeRequest;
import com.bankingsystem.card.dto.TransactionResponse;
import com.bankingsystem.card.dto.transactions.CustomerDto;
import com.bankingsystem.card.dto.transactions.WithdrawRequest;
import com.bankingsystem.card.entity.Card;
import com.bankingsystem.card.entity.CardAction;
import com.bankingsystem.card.entity.CardAuthorisation;
import com.bankingsystem.card.entity.CardStatus;
import com.bankingsystem.card.entity.LimitPeriod;
import com.bankingsystem.card.exception.AccountNotFoundException;
import com.bankingsystem.card.exception.ForbiddenOperationException;
import com.bankingsystem.card.exception.CardCurrencyUnsupportedException;
import com.bankingsystem.card.exception.CardExpiredException;
import com.bankingsystem.card.exception.CardInternationalUseDisabledException;
import com.bankingsystem.card.exception.CardLimitsInconsistentException;
import com.bankingsystem.card.exception.CardNotActiveException;
import com.bankingsystem.card.exception.CardNotFoundException;
import com.bankingsystem.card.exception.CardPaymentDeclinedException;
import com.bankingsystem.card.exception.CardPeriodLimitExceededException;
import com.bankingsystem.card.exception.CardPinIncorrectException;
import com.bankingsystem.card.exception.CardPinLockedException;
import com.bankingsystem.card.exception.CardTransactionLimitExceededException;
import com.bankingsystem.card.helper.CallerIdentity;
import com.bankingsystem.card.helper.CardMapper;
import com.bankingsystem.card.issuing.AuthorisationDecision;
import com.bankingsystem.card.issuing.AuthorisationPolicy;
import com.bankingsystem.card.issuing.CardNumberGenerator;
import com.bankingsystem.card.issuing.CardPin;
import com.bankingsystem.card.issuing.CardSettings;
import com.bankingsystem.card.repository.CardRepository;
import com.bankingsystem.contract.ApiFailure;
import com.bankingsystem.contract.ApiResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Everything a card does. Every change writes an audit entry, and every payment is decided here
 * against the card as it is stored, never against what a screen chose to show.
 */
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
    private final CardAuditLog cardAuditLog;
    private final CardAuthorisationLedger cardAuthorisationLedger;
    private final PinAttemptCounter pinAttemptCounter;
    private final CardSettings cardSettings;

    public CardDto createCard(CreateCardRequest request) {
        AccountDto account = getAccountOrThrow(request.getAccountId());
        CallerIdentity.requireOwnership(account.getCustomerId());
        CustomerDto customer = getCustomerOrThrow(account.getCustomerId());

        Card card = CardNumberGenerator.issue(account.getId(), request.getCardType(), request.getCardNetwork(),
                customer.getFirstName() + " " + customer.getLastName());
        Card saved = cardRepository.save(card);
        cardAuditLog.record(saved.getId(), CardAction.ISSUED,
                request.getCardNetwork() + " " + request.getCardType() + " card issued on account "
                        + account.getAccountNumber());
        notify(customer, "New Card Created",
                "Dear " + customer.getFirstName() + ", your new card ending in " + last4(saved.getCardNumber())
                        + " has been successfully created.");
        return masked(saved);
    }

    @Transactional(readOnly = true)
    public CardDto getCardById(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        return masked(card);
    }

    @Transactional(readOnly = true)
    public List<CardDto> getCardsOfAccountForStaff(Long accountId) {
        return cardRepository.findByAccountId(accountId).stream().map(this::masked).toList();
    }

    public List<CardDto> getCardsByAccountId(Long accountId) {
        AccountDto account = getAccountOrThrow(accountId);
        CallerIdentity.requireOwnership(account.getCustomerId());
        return cardRepository.findByAccountId(accountId).stream().map(this::masked).toList();
    }

    public CardDto freezeCard(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        if (card.getStatus() != CardStatus.ACTIVE) {
            throw new CardNotActiveException("Only an active card can be frozen.");
        }
        card.setStatus(CardStatus.FROZEN);
        Card saved = cardRepository.save(card);
        cardAuditLog.record(cardId, CardAction.FROZEN, "Card frozen by its owner");
        notifyCardOwner(card, "Card Frozen",
                "your card ending in " + last4(card.getCardNumber()) + " has been frozen. You can unfreeze it anytime.");
        return masked(saved);
    }

    public CardDto unfreezeCard(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        if (card.getStatus() != CardStatus.FROZEN) {
            throw new CardNotActiveException("Only a frozen card can be unfrozen.");
        }
        card.setStatus(CardStatus.ACTIVE);
        Card saved = cardRepository.save(card);
        cardAuditLog.record(cardId, CardAction.UNFROZEN, "Card unfrozen by its owner");
        notifyCardOwner(card, "Card Unfrozen",
                "your card ending in " + last4(card.getCardNumber()) + " is active again.");
        return masked(saved);
    }

    public CardDto blockCard(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        requireNotCancelled(card);
        card.setStatus(CardStatus.BLOCKED);
        Card saved = cardRepository.save(card);
        cardAuditLog.record(cardId, CardAction.BLOCKED, "Card blocked as lost or stolen");
        notifyCardOwner(card, "Card Blocked",
                "your card ending in " + last4(card.getCardNumber())
                        + " has been blocked and cannot be used again. Order a replacement when you are ready.");
        return masked(saved);
    }

    public CardDto cancelCard(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        requireNotCancelled(card);
        card.setStatus(CardStatus.CANCELLED);
        Card saved = cardRepository.save(card);
        cardAuditLog.record(cardId, CardAction.CANCELLED, "Card cancelled by its owner");
        notifyCardOwner(card, "Card Cancelled",
                "your card ending in " + last4(card.getCardNumber()) + " has been cancelled.");
        return masked(saved);
    }

    public CardDto replaceCard(Long cardId) {
        Card oldCard = findOrThrow(cardId);
        requireCardOwnership(oldCard);
        requireNotCancelled(oldCard);

        Card replacement = CardNumberGenerator.issue(oldCard.getAccountId(), oldCard.getCardType(),
                oldCard.getCardNetwork(), oldCard.getCardHolderName());
        replacement.setPerTransactionLimit(oldCard.getPerTransactionLimit());
        replacement.setPeriodLimit(oldCard.getPeriodLimit());
        replacement.setPeriodType(oldCard.getPeriodType());
        replacement.setInternationalEnabled(oldCard.isInternationalEnabled());
        Card savedReplacement = cardRepository.save(replacement);

        oldCard.setStatus(CardStatus.INACTIVE);
        cardRepository.save(oldCard);

        cardAuditLog.record(oldCard.getId(), CardAction.REPLACED,
                "Replaced by the card ending in " + last4(savedReplacement.getCardNumber()));
        cardAuditLog.record(savedReplacement.getId(), CardAction.ISSUED,
                "Replacement for the card ending in " + last4(oldCard.getCardNumber()));
        notifyCardOwner(oldCard, "Card Replaced",
                "your card ending in " + last4(oldCard.getCardNumber())
                        + " has been replaced by a card ending in " + last4(savedReplacement.getCardNumber())
                        + ". Set a new PIN for the new card.");
        return masked(savedReplacement);
    }

    public CardDto setInternationalUse(Long cardId, boolean enabled) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        requireNotCancelled(card);
        card.setInternationalEnabled(enabled);
        Card saved = cardRepository.save(card);
        cardAuditLog.record(cardId,
                enabled ? CardAction.INTERNATIONAL_USE_ON : CardAction.INTERNATIONAL_USE_OFF,
                "International use turned " + (enabled ? "on" : "off"));
        notifyCardOwner(card, "Card international use",
                "international use on your card ending in " + last4(card.getCardNumber()) + " is now "
                        + (enabled ? "on." : "off. Payments in a foreign currency will be refused."));
        return masked(saved);
    }

    public CardDto setLimits(Long cardId, CardLimitsRequest request) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        requireNotCancelled(card);
        if (request.getPeriodLimit() != null && request.getPerTransactionLimit() != null
                && request.getPerTransactionLimit().compareTo(request.getPeriodLimit()) > 0) {
            throw new CardLimitsInconsistentException(
                    "A per-transaction limit cannot be larger than the limit for the whole period.");
        }
        card.setPerTransactionLimit(request.getPerTransactionLimit());
        card.setPeriodLimit(request.getPeriodLimit());
        card.setPeriodType(request.getPeriodType() == null ? card.getPeriodType() : request.getPeriodType());
        Card saved = cardRepository.save(card);
        cardAuditLog.record(cardId, CardAction.LIMITS_CHANGED,
                "Per payment " + describeLimit(card.getPerTransactionLimit())
                        + ", per " + card.getPeriodType().name().toLowerCase(Locale.ROOT) + " "
                        + describeLimit(card.getPeriodLimit()));
        notifyCardOwner(card, "Card limits changed",
                "the limits on your card ending in " + last4(card.getCardNumber()) + " have been updated.");
        return masked(saved);
    }

    public CardDto changePin(Long cardId, PinChangeRequest request) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        requireNotCancelled(card);
        if (card.getPinLockedUntil() != null && card.getPinLockedUntil().isAfter(LocalDateTime.now())) {
            throw new CardPinLockedException(
                    "Too many wrong PINs on this card. Try again after " + card.getPinLockedUntil() + ".");
        }
        if (card.getPinHash() != null
                && (request.getCurrentPin() == null || !CardPin.matches(request.getCurrentPin(), card.getPinHash()))) {
            pinAttemptCounter.recordWrongPin(card);
            if (card.getPinLockedUntil() != null) {
                throw new CardPinLockedException("Too many wrong PINs on this card. The PIN is locked for a while.");
            }
            throw new CardPinIncorrectException("That is not this card's current PIN.");
        }
        card.setPinHash(CardPin.hash(request.getNewPin()));
        card.setPinAttempts(0);
        card.setPinLockedUntil(null);
        Card saved = cardRepository.save(card);
        cardAuditLog.record(cardId, CardAction.PIN_CHANGED, "Card PIN changed");
        notifyCardOwner(card, "Card PIN changed",
                "the PIN on your card ending in " + last4(card.getCardNumber()) + " has been changed.");
        return masked(saved);
    }

    @Transactional(readOnly = true)
    public List<CardAuthorisationDto> authorisations(Long cardId) {
        Card card = findOrThrow(cardId);
        requireCardOwnership(card);
        return cardAuthorisationLedger.recent(cardId).stream().map(this::toDto).toList();
    }

    /**
     * The point where a card payment is authorised. The international-use rule, the
     * per-transaction limit and the period limit are all decided here, from the stored card.
     */
    @org.springframework.transaction.annotation.Transactional
    public CardAuthorisationDto authorise(Long cardId, AuthorisationRequest request) {
        // The card is taken with its row locked, so the period's spend cannot change under the
        // decision and two payments at the same moment cannot both fit under one limit.
        Card card = cardRepository.findByIdForAuthorisation(cardId)
                .orElseThrow(() -> new CardNotFoundException("Card with ID " + cardId + " not found."));
        requireCardOwnership(card);

        String currency = request.getCurrency().trim().toUpperCase(Locale.ROOT);
        BigDecimal rate = cardSettings.rateFor(currency);
        if (rate == null) {
            throw new CardCurrencyUnsupportedException("This bank has no rate for " + currency + ".");
        }
        BigDecimal amountInEgp = request.getAmount().multiply(rate).setScale(2, RoundingMode.HALF_UP);
        boolean foreignCurrency = !cardSettings.isAccountCurrency(currency);
        BigDecimal spentThisPeriod = cardAuthorisationLedger.spendThisPeriod(cardId, card.getPeriodType());

        AuthorisationDecision decision = AuthorisationPolicy.decide(card, amountInEgp, foreignCurrency,
                spentThisPeriod, LocalDate.now(cardSettings.zone()));

        CardAuthorisation attempt = CardAuthorisation.builder()
                .cardId(cardId)
                .merchant(request.getMerchant().trim())
                .amount(request.getAmount())
                .currency(currency)
                .exchangeRate(rate)
                .amountInEgp(amountInEgp)
                .reference(reference())
                .occurredAt(Instant.now())
                .build();

        if (!decision.approved()) {
            return refuse(card, attempt, decision.declineCode());
        }

        // The row goes in before the money moves: an approved payment whose record failed to
        // save would leave the balance changed with nothing to explain it.
        CardAuthorisation pending = cardAuthorisationLedger.recordPending(attempt);

        ApiResponse<TransactionResponse> debit;
        try {
            debit = transactionClient.withdraw(WithdrawRequest.builder()
                    .accountId(card.getAccountId())
                    .amount(amountInEgp)
                    .description("Card payment · " + pending.getMerchant())
                    .build(), pending.getReference());
        } catch (Exception e) {
            log.warn("The account behind card {} could not pay {} EGP: {}", cardId, amountInEgp, e.getMessage());
            return refuse(card, pending, "CARD_PAYMENT_DECLINED");
        }
        if (debit == null || !debit.isSuccess()) {
            return refuse(card, pending, "CARD_PAYMENT_DECLINED");
        }

        CardAuthorisation saved = cardAuthorisationLedger.recordApproved(pending);
        cardAuditLog.record(cardId, CardAction.AUTHORISATION_APPROVED,
                pending.getMerchant() + " for " + MoneyText.amount(amountInEgp) + " EGP approved, reference "
                        + pending.getReference());
        return toDto(saved);
    }

    private CardAuthorisationDto refuse(Card card, CardAuthorisation attempt, String declineCode) {
        attempt.setDeclineCode(declineCode);
        cardAuthorisationLedger.recordDeclined(attempt);
        cardAuditLog.record(card.getId(), CardAction.AUTHORISATION_DECLINED,
                attempt.getMerchant() + " for " + MoneyText.amount(attempt.getAmountInEgp()) + " EGP refused: "
                        + declineCode);
        throw failureFor(declineCode, declineMessage(declineCode, card, attempt.getCurrency(),
                attempt.getAmountInEgp()));
    }

    private ApiFailure failureFor(String code, String message) {
        return switch (code) {
            case "CARD_NOT_ACTIVE" -> new CardNotActiveException(message);
            case "CARD_EXPIRED" -> new CardExpiredException(message);
            case "CARD_INTERNATIONAL_USE_DISABLED" -> new CardInternationalUseDisabledException(message);
            case "CARD_TRANSACTION_LIMIT_EXCEEDED" -> new CardTransactionLimitExceededException(message);
            case "CARD_PERIOD_LIMIT_EXCEEDED" -> new CardPeriodLimitExceededException(message);
            default -> new CardPaymentDeclinedException(message);
        };
    }

    private String declineMessage(String code, Card card, String currency, BigDecimal amountInEgp) {
        return switch (code) {
            case "CARD_NOT_ACTIVE" -> "This card is "
                    + card.getStatus().name().toLowerCase(Locale.ROOT) + " and cannot pay.";
            case "CARD_EXPIRED" -> "This card expired on " + card.getExpiryDate() + ".";
            case "CARD_INTERNATIONAL_USE_DISABLED" -> "International use is off for this card, so a payment in "
                    + currency + " is refused.";
            case "CARD_TRANSACTION_LIMIT_EXCEEDED" -> "This payment of " + MoneyText.amount(amountInEgp)
                    + " EGP is above the card's per-transaction limit of "
                    + MoneyText.amount(card.getPerTransactionLimit()) + " EGP.";
            case "CARD_PERIOD_LIMIT_EXCEEDED" -> "This payment of " + MoneyText.amount(amountInEgp)
                    + " EGP would take the card past its "
                    + card.getPeriodType().name().toLowerCase(Locale.ROOT) + " limit of "
                    + MoneyText.amount(card.getPeriodLimit()) + " EGP.";
            default -> "The payment was declined.";
        };
    }

    private void requireNotCancelled(Card card) {
        if (card.getStatus() == CardStatus.CANCELLED) {
            throw new CardNotActiveException("This card is cancelled and cannot be changed.");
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
        ApiResponse<AccountDto> response;
        try {
            response = accountClient.getAccountById(accountId);
        } catch (FeignException.Forbidden forbidden) {
            throw new ForbiddenOperationException("You do not have access to this card");
        } catch (FeignException.NotFound missing) {
            throw new AccountNotFoundException("Bank account with ID " + accountId + " not found.");
        }
        if (response == null || response.getData() == null) {
            throw new AccountNotFoundException("Bank account with ID " + accountId + " not found.");
        }
        return response.getData();
    }

    private CustomerDto getCustomerOrThrow(Long customerId) {
        ApiResponse<CustomerDto> response;
        try {
            response = customerClient.getCustomerById(customerId);
        } catch (FeignException.Forbidden forbidden) {
            throw new ForbiddenOperationException("You do not have access to this card");
        } catch (FeignException.NotFound missing) {
            throw new AccountNotFoundException("Customer with ID " + customerId + " not found.");
        }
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

    private CardAuthorisationDto toDto(CardAuthorisation authorisation) {
        return CardAuthorisationDto.builder()
                .id(authorisation.getId())
                .merchant(authorisation.getMerchant())
                .amount(authorisation.getAmount())
                .currency(authorisation.getCurrency())
                .exchangeRate(authorisation.getExchangeRate())
                .amountInEgp(authorisation.getAmountInEgp())
                .outcome(authorisation.getOutcome())
                .declineCode(authorisation.getDeclineCode())
                .reference(authorisation.getReference())
                .occurredAt(authorisation.getOccurredAt())
                .build();
    }

    private String describeLimit(BigDecimal limit) {
        return limit == null ? "no limit" : MoneyText.amount(limit) + " EGP";
    }

    private String reference() {
        return "CA-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
    }

    private CardDto masked(Card card) {
        CardDto response = cardMapper.toCardDto(card);
        response.setCardNumber("**** **** **** " + last4(card.getCardNumber()));
        response.setPinSet(card.getPinHash() != null);
        return response;
    }

    private String last4(String cardNumber) {
        if (cardNumber == null || cardNumber.length() < 4) {
            return "****";
        }
        return cardNumber.substring(cardNumber.length() - 4);
    }
}
