package com.bankingsystem.user.service;

import java.time.Duration;

public interface LoginAttemptStore {

    long increment(String key, Duration window);

    long count(String key);

    void clear(String key);

    void remember(String key, String value, Duration ttl);

    boolean rememberIfAbsent(String key, String value, Duration ttl);

    String recall(String key);
}
