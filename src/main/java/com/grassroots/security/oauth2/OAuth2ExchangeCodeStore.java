package com.grassroots.security.oauth2;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class OAuth2ExchangeCodeStore {

    @Getter
    @AllArgsConstructor
    public static class ExchangeRecord {
        private final String email;
        private final String role;
        private final String name;
        private final Instant expiresAt;
    }

    private final Map<String, ExchangeRecord> codeStore = new ConcurrentHashMap<>();

    public String issueExchangeCode(String email, String role, String name) {
        cleanExpiredCodes();
        String code = UUID.randomUUID().toString();
        codeStore.put(code, new ExchangeRecord(email, role, name, Instant.now().plusSeconds(300))); // 5 minute TTL
        return code;
    }

    public ExchangeRecord consumeCode(String code) {
        cleanExpiredCodes();
        if (code == null || code.isBlank()) return null;
        ExchangeRecord record = codeStore.remove(code);
        if (record == null || record.getExpiresAt().isBefore(Instant.now())) {
            return null;
        }
        return record;
    }

    private void cleanExpiredCodes() {
        Instant now = Instant.now();
        codeStore.entrySet().removeIf(entry -> entry.getValue().getExpiresAt().isBefore(now));
    }
}
