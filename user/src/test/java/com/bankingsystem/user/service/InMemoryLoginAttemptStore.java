package com.bankingsystem.user.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

class InMemoryLoginAttemptStore implements LoginAttemptStore {

    private final Map<String, Entry> entries = new ConcurrentHashMap<>();
    private final MutableClock clock;

    InMemoryLoginAttemptStore() {
        this(new MutableClock(Instant.parse("2026-01-01T00:00:00Z")));
    }

    InMemoryLoginAttemptStore(MutableClock clock) {
        this.clock = clock;
    }

    void advance(Duration amount) {
        clock.advance(amount);
    }

    @Override
    public long increment(String key, Duration window) {
        Entry current = live(key);
        long attempts = current == null ? 1 : Long.parseLong(current.value) + 1;
        entries.put(key, new Entry(Long.toString(attempts), current == null ? clock.instant().plus(window) : current.expiresAt));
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
        entries.put(key, new Entry(value, clock.instant().plus(ttl)));
    }

    @Override
    public boolean rememberIfAbsent(String key, String value, Duration ttl) {
        if (live(key) != null) {
            return false;
        }
        entries.put(key, new Entry(value, clock.instant().plus(ttl)));
        return true;
    }

    @Override
    public String recall(String key) {
        Entry current = live(key);
        return current == null ? null : current.value;
    }

    private Entry live(String key) {
        Entry current = entries.get(key);
        if (current != null && !current.expiresAt.isAfter(clock.instant())) {
            entries.remove(key);
            return null;
        }
        return current;
    }

    private record Entry(String value, Instant expiresAt) {
    }
}
