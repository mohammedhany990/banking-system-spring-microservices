package com.bankingsystem.user.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

class InMemoryLoginAttemptStore implements LoginAttemptStore {

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private Instant now = Instant.parse("2026-01-01T00:00:00Z");

    void advance(Duration amount) {
        now = now.plus(amount);
    }

    @Override
    public long increment(String key, Duration window) {
        Entry current = live(key);
        long attempts = current == null ? 1 : Long.parseLong(current.value) + 1;
        entries.put(key, new Entry(Long.toString(attempts), current == null ? now.plus(window) : current.expiresAt));
        return attempts;
    }

    @Override
    public long count(String key) {
        Entry current = live(key);
        return current == null ? 0 : Long.parseLong(current.value);
    }

    @Override
    public void clear(String key) {
        entries.remove(key);
    }

    @Override
    public void remember(String key, String value, Duration ttl) {
        entries.put(key, new Entry(value, now.plus(ttl)));
    }

    @Override
    public String recall(String key) {
        Entry current = live(key);
        return current == null ? null : current.value;
    }

    private Entry live(String key) {
        Entry current = entries.get(key);
        if (current != null && !current.expiresAt.isAfter(now)) {
            entries.remove(key);
            return null;
        }
        return current;
    }

    private record Entry(String value, Instant expiresAt) {
    }
}
