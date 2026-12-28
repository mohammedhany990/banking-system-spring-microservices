package com.bankingsystem.notification.email;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.notification.client.CustomerDirectoryClient;
import com.bankingsystem.notification.client.CustomerProfile;
import com.bankingsystem.security.InternalCallToken;

import lombok.extern.slf4j.Slf4j;

/**
 * Which language this customer's email is written in.
 *
 * <p>The customer record is the one place that knows, and it is read rather than copied into every
 * service that raises a notification, so a customer who switches language starts getting the other
 * one from the next email. The answer is kept for a few minutes: a burst of notices about one
 * change is one lookup.
 *
 * <p>A record that cannot be read is not a reason to hold a security email back. The message goes
 * out in English, which is what it would have been before the bank had a second language, and the
 * lookup is tried again next time instead of being remembered.
 */
@Service
@Slf4j
public class RecipientLanguage {

    private static final Duration CACHE_LIFETIME = Duration.ofMinutes(10);
    private static final int MAX_CACHED_CUSTOMERS = 10_000;

    private final CustomerDirectoryClient customers;
    private final String serviceToken;
    private final Map<Long, CachedLanguage> cache = new ConcurrentHashMap<>();

    public RecipientLanguage(CustomerDirectoryClient customers, InternalCallToken internalCallToken) {
        this.customers = customers;
        this.serviceToken = internalCallToken.value();
    }

    public EmailLanguage of(Long customerId) {
        if (customerId == null) {
            return EmailLanguage.EN;
        }
        CachedLanguage cached = cache.get(customerId);
        if (cached != null && cached.validAt(Instant.now())) {
            return cached.language();
        }
        try {
            ApiResponse<CustomerProfile> response = customers.getCustomerById(customerId, serviceToken);
            CustomerProfile profile = response == null ? null : response.getData();
            EmailLanguage language = EmailLanguage.from(profile == null ? null : profile.getPreferredLanguage());
            remember(customerId, language);
            return language;
        } catch (RuntimeException failure) {
            log.warn("Could not read the language of customer {}; writing this email in English", customerId, failure);
            return EmailLanguage.EN;
        }
    }

    private void remember(Long customerId, EmailLanguage language) {
        if (cache.size() >= MAX_CACHED_CUSTOMERS) {
            cache.clear();
        }
        cache.put(customerId, new CachedLanguage(language, Instant.now().plus(CACHE_LIFETIME)));
    }

    private record CachedLanguage(EmailLanguage language, Instant expiresAt) {

        boolean validAt(Instant now) {
            return now.isBefore(expiresAt);
        }
    }
}
