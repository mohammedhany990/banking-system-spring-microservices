package com.bankingsystem.account.service;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.bankingsystem.account.exception.TooManyLookupsException;

/**
 * Caps how often one signed-in caller may ask what an account number is.
 *
 * Walking a range of numbers to find the customers behind them needs thousands of tries, while
 * a person checking a payee needs a handful, so a small ceiling per minute costs a real
 * customer nothing and makes a sweep impractical. The count is per service instance and starts
 * again when the service restarts; the random account numbers are the part that does not.
 */
@Component
public class AccountLookupRateLimiter {

    private static final long WINDOW_MILLIS = 60_000;
    private static final int CALLERS_BEFORE_FORGETTING = 10_000;

    private final Map<String, Deque<Long>> lookups = new ConcurrentHashMap<>();
    private final int maxPerMinute;

    public AccountLookupRateLimiter(
            @Value("${banking.account-lookup.max-per-minute:20}") int maxPerMinute) {
        this.maxPerMinute = maxPerMinute > 0 ? maxPerMinute : 20;
    }

    public void check(String caller) {
        long now = System.currentTimeMillis();
        Deque<Long> window = lookups.computeIfAbsent(caller, key -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() >= WINDOW_MILLIS) {
                window.pollFirst();
            }
            if (window.size() >= maxPerMinute) {
                throw new TooManyLookupsException();
            }
            window.addLast(now);
        }
        forgetCallersWhoStopped(now);
    }

    /** Keeps the map from growing with every customer who ever looked a number up. */
    private void forgetCallersWhoStopped(long now) {
        if (lookups.size() <= CALLERS_BEFORE_FORGETTING) {
            return;
        }
        lookups.entrySet().removeIf(entry -> {
            Deque<Long> window = entry.getValue();
            synchronized (window) {
                Long newest = window.peekLast();
                return newest == null || now - newest >= WINDOW_MILLIS;
            }
        });
    }
}
