package com.tuapp.todo.service;

import com.tuapp.todo.model.RefreshToken;
import com.tuapp.todo.model.User;
import com.tuapp.todo.model.Role;
import com.tuapp.todo.repository.RefreshTokenRepository;

import org.springframework.stereotype.Service;

import org.springframework.beans.factory.annotation.Value;

import org.springframework.security.authentication.BadCredentialsException;

import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

import java.time.LocalDateTime;
import java.time.Clock;

import java.util.Base64;
import java.util.HexFormat;


/**
 * Issues, rotates and revokes refresh tokens.
 *
 * - Opaque: a random value with no claims; the server looks it up in the database
 *   (RFC 6749 describes refresh tokens as opaque to the client).
 * - Server-side and revocable: unlike the JWT access token, a row in refresh_tokens
 *   can be revoked at any time (RFC 7009 defines token revocation).
 * - Rotation with reuse detection: each refresh token is single-use. RFC 9700 requires
 *   refresh tokens of public clients to be either sender-constrained or rotated with
 *   replay detection; this class does the latter.
 * - Hash at rest: only the SHA-256 hash is stored (defense in depth, common practice)
 */
@Service
public class RefreshTokenService {

    public record Rotation(Long userId, Role role, String refreshToken) {}

    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository repository;
    private final long expirationDays;
    private final SecureRandom secureRandom = new SecureRandom();

    private final Clock clock;

    public RefreshTokenService(RefreshTokenRepository repository, Clock clock, @Value("${app.refresh-token.expiration-days}") long expirationDays) {
        this.repository = repository;
        this.expirationDays = expirationDays;
        this.clock = clock;
    }

    /**
     * 256 bits from a CSPRNG: unguessable (RFC 6749 section 10.10 on credential guessing)
     * @return
     */
    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * The token is random and long, so a fast hash is enough (no BCrypt needed), and it
     * allows lookup by hash, which a salted password hash would not.
     * @param rawToken
     * @return
     */
    private String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    @Transactional
    public String issue(User user) {
        String rawToken = generateRawToken();
        String hashedToken = hash(rawToken);

        RefreshToken token = new RefreshToken();
        token.setTokenHash(hashedToken);
        token.setUser(user);
        token.setExpiresAt( LocalDateTime.now(clock).plusDays(expirationDays) ); // UPDATE: added parameter clock to allow controlled time tests

        repository.save(token);
        // The clear value is returned once and never stored
        return rawToken;
    }

    /**
     * Rotates the received token.
     * noRollbackFor: on reuse we revoke the user's tokens and then throw. Without this,
     * the exception would roll back that revocation and the stolen token chain would stay valid
     * @param rawToken
     * @return
     */
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public Rotation rotate(String rawToken) {
        RefreshToken stored = repository.findByTokenHash( hash(rawToken) )
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));
        LocalDateTime now = LocalDateTime.now(clock); // UPDATE: added parameter clock to allow controlled time tests

        // if reuse of an already rotated or revoked token (RFC 9700 replay detection)
        if (stored.getRevokedAt() != null) {
            // assume theft and revoke every active token of the user
            repository.revokeAllByUserId(stored.getUser().getId(), now);
            throw new BadCredentialsException("Invalid refresh token");
        }
        if (stored.getExpiresAt().isBefore(now)) {
            throw new BadCredentialsException("Invalid refresh token");
        }

        // Single use: the presented token is revoked and replaced by a new one
        stored.setRevokedAt(now);
        String newRawToken = issue(stored.getUser());
        return new Rotation(stored.getUser().getId(), stored.getUser().getRole(), newRawToken);
    }

    /**
     * Revokes the received token.
     * Idempotent: unknown or already revoked tokens are ignored, so the response
     * does not reveal whether a token existed (RFC 7009 answers 200 for invalid tokens too)
     * @param rawToken
     */
    @Transactional
    public void revoke(String rawToken) {
        repository.findByTokenHash( hash(rawToken) )
                .filter(token -> token.getRevokedAt() == null)
                .ifPresent(token -> token.setRevokedAt(LocalDateTime.now(clock))); // UPDATE: added parameter clock to allow controlled time tests
    }

}
