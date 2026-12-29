package com.bankingsystem.user.service;

import java.time.Duration;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RedisLoginAttemptStore implements LoginAttemptStore {

    private final StringRedisTemplate redisTemplate;

    @Override
    public long increment(String key, Duration window) {
        Long attempts = redisTemplate.opsForValue().increment(key);
        if (attempts != null && attempts == 1L) {
            redisTemplate.expire(key, window);
        }
        return attempts == null ? 0L : attempts;
    }

    @Override
    public long count(String key) {
        String stored = redisTemplate.opsForValue().get(key);
        return stored == null ? 0L : Long.parseLong(stored);
    }

    @Override
    public void clear(String key) {
        redisTemplate.delete(key);
    }

    @Override
    public void remember(String key, String value, Duration ttl) {
        redisTemplate.opsForValue().set(key, value, ttl);
    }

    @Override
    public boolean rememberIfAbsent(String key, String value, Duration ttl) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, value, ttl));
    }

    @Override
    public String recall(String key) {
        return redisTemplate.opsForValue().get(key);
    }
}
