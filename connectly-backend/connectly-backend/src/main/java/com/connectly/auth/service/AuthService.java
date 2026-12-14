package com.connectly.auth.service;

import com.connectly.auth.dto.AuthDtos.Tokens;
import com.connectly.auth.repository.RefreshTokenRepository;
import com.connectly.user.service.UserService;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;

@Service
public class AuthService {
    private static final long ACCESS_SECONDS = 900;
    private final SecureRandom random = new SecureRandom();
    private final UserService users;
    private final RefreshTokenRepository sessions;
    private final JwtEncoder encoder;

    public AuthService(UserService users, RefreshTokenRepository sessions, JwtEncoder encoder) {
        this.users = users;
        this.sessions = sessions;
        this.encoder = encoder;
    }

    @Transactional
    public Optional<Tokens> login(String username, String password) {
        return users.authenticate(username, password).map(id -> issue(id, UUID.randomUUID()));
    }

    @Transactional
    public Optional<Tokens> refresh(String raw) {
        return sessions.lockSession(hash(raw)).flatMap(session -> {
            // Return normally even on replay so the revocation commits before HTTP 401.
            sessions.revoke(session.familyId());
            if (session.revoked() || session.expired()) {
                return Optional.empty();
            }
            return Optional.of(issue(session.userId(), session.familyId()));
        });
    }

    @Transactional
    public void logout(String raw) {
        sessions.lockSession(hash(raw)).ifPresent(session -> sessions.revoke(session.familyId()));
    }

    private Tokens issue(long user, UUID family) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.insert(user, family, hash(refresh));

        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("connectly").subject(Long.toString(user))
                .issuedAt(now).expiresAt(now.plusSeconds(ACCESS_SECONDS)).id(UUID.randomUUID().toString()).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String access = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Tokens(access, refresh, "Bearer", ACCESS_SECONDS);
    }

    private static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
