package com.connectly.message.service;

import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class SendRateLimiter {
    private final Map<Long, Integer> attempts = new HashMap<>();
    private long window = -1;

    public synchronized boolean allow(long user) {
        long current = System.currentTimeMillis() / 60_000;
        if (current != window) {
            window = current;
            attempts.clear();
        }
        if (attempts.getOrDefault(user, 0) >= 60) {
            return false;
        }
        attempts.merge(user, 1, Integer::sum);
        return true;
    }
}
