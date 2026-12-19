package com.connectly.auth.service;

import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class LoginLimiter {
    private final Map<String, Integer> attempts = new HashMap<>();
    private long window = -1;

    public synchronized boolean allow(String address) {
        long minute = System.currentTimeMillis() / 60_000;
        if (minute != window) {
            attempts.clear();
            window = minute;
        }
        if (attempts.size() >= 10000 && !attempts.containsKey(address)) {
            return false;
        }
        return attempts.merge(address, 1, Integer::sum) <= 10;
    }
}
