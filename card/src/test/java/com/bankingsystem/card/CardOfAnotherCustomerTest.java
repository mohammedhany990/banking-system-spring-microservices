package com.bankingsystem.card;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.bankingsystem.card.client.AccountClient;
import com.bankingsystem.card.client.CustomerClient;
import com.bankingsystem.card.client.NotificationClient;
import com.bankingsystem.card.client.TransactionClient;
import com.bankingsystem.card.entity.Card;
import com.bankingsystem.card.entity.CardNetwork;
import com.bankingsystem.card.entity.CardStatus;
import com.bankingsystem.card.entity.CardType;
import com.bankingsystem.card.exception.ForbiddenOperationException;
import com.bankingsystem.card.helper.CardMapper;
import com.bankingsystem.card.repository.CardRepository;
import com.bankingsystem.card.service.CardAuditLog;
import com.bankingsystem.card.service.CardAuthorisationLedger;
import com.bankingsystem.card.service.CardService;
import com.bankingsystem.card.issuing.CardSettings;
import com.bankingsystem.card.service.PinAttemptCounter;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;

import feign.FeignException;
import feign.Request;
import feign.Response;

/**
 * The card service asks the account service whose account a card belongs to, because the card row
 * carries only the account id. When that call is refused, the refusal is the customer's: it must
 * arrive as a 403, not as a 500 that reads like the bank broke.
 */
class CardOfAnotherCustomerTest {

    private CardRepository cards;
    private AccountClient accounts;
    private CardService service;

    @BeforeEach
    void setUp() {
        cards = mock(CardRepository.class);
        accounts = mock(AccountClient.class);
        service = new CardService(cards, accounts, mock(CustomerClient.class), mock(CardMapper.class),
                mock(TransactionClient.class), mock(NotificationClient.class), mock(CardAuditLog.class),
                mock(CardAuthorisationLedger.class), mock(PinAttemptCounter.class), mock(CardSettings.class));
        when(cards.findById(7L)).thenReturn(Optional.of(Card.builder()
                .id(7L)
                .accountId(3L)
                .cardNumber("4111111111111111")
                .cardHolderName("Journey Tester")
                .cardType(CardType.DEBIT)
                .cardNetwork(CardNetwork.VISA)
                .status(CardStatus.ACTIVE)
                .build()));
        CallerContext.set(new AuthenticatedCaller("stranger", 9002L, 8L, "CUSTOMER"));
    }

    @AfterEach
    void tearDown() {
        CallerContext.clear();
    }

    @Test
    void aCardOnAnAccountTheCallerCannotSeeIsForbiddenRatherThanAnInternalError() {
        when(accounts.getAccountById(3L)).thenThrow(feign(403));

        ForbiddenOperationException refused = assertThrows(ForbiddenOperationException.class,
                () -> service.getCardById(7L));

        assertEquals(HttpStatus.FORBIDDEN, refused.getStatus());
    }

    private FeignException feign(int status) {
        Request request = Request.create(Request.HttpMethod.GET, "/api/v1/accounts/3",
                java.util.Map.of(), null, java.nio.charset.StandardCharsets.UTF_8, null);
        Response response = Response.builder()
                .status(status)
                .reason("refused")
                .request(request)
                .headers(java.util.Map.of())
                .build();
        return FeignException.errorStatus("AccountClient#getAccountById", response);
    }
}
