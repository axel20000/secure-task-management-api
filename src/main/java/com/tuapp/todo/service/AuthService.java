package com.tuapp.todo.service;

import com.tuapp.todo.dto.LoginRequestDTO;
import com.tuapp.todo.dto.LoginResponseDTO;
import com.tuapp.todo.dto.RefreshRequestDTO;
import com.tuapp.todo.model.User;
import com.tuapp.todo.model.Role;

import org.springframework.stereotype.Service;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import org.springframework.beans.factory.annotation.Value;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.time.Clock;

import java.util.List;

@Service
public class AuthService {

    private final UserService userService;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final long expirationMinutes;

    private final Clock clock;

    public AuthService(UserService userService, RefreshTokenService refreshTokenService, PasswordEncoder passwordEncoder,
                       JwtEncoder jwtEncoder, Clock clock, @Value("${app.jwt.expiration-minutes}") long expirationMinutes) {
        this.userService = userService;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.expirationMinutes = expirationMinutes;
        this.clock = clock;
    }

    public LoginResponseDTO login(LoginRequestDTO dto) {
        User user = userService.findByEmail(dto.getEmail())
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

        if (!passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new BadCredentialsException("Invalid credentials");
        }

        // Token response with both tokens (RFC 6749 section 5.1). Spring Security already
        // sends Cache-Control: no-store, which that section requires for token responses.
        return new LoginResponseDTO( issueAccessToken(user.getId(), user.getRole()), refreshTokenService.issue(user), expirationMinutes);
    }

    /**
     * Exchanges a refresh token for a new access token and a new refresh token.
     * The presented token is consumed (rotation, see RefreshTokenService).
     * @param dto
     * @return
     */
    public LoginResponseDTO refresh(RefreshRequestDTO dto) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(dto.getRefreshToken());
        return new LoginResponseDTO( issueAccessToken(rotation.userId(), rotation.role()), rotation.refreshToken(), expirationMinutes);
    }

    public void logout(RefreshRequestDTO dto) {
        refreshTokenService.revoke(dto.getRefreshToken());
    }

    /**
     * Short-lived and stateless: it cannot be revoked before it expires, 
     * so its lifetime is kept short and the revokable refresh token carries the long-lived session
     * @param userId
     * @return
     */
    private String issueAccessToken(Long userId, Role role) {
        Instant now = Instant.now(clock); // UPDATE: added clock parameter to allow tests with controlled time value
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(userId))
                .issuedAt(now)
                .expiresAt(now.plus(expirationMinutes, ChronoUnit.MINUTES))
                // Array on purpose: the format stays valid if a user ever has several roles
                // No "ROLE_" prefix here: that is a Spring convention added when converting
                .claim("roles", List.of(role.name()))
                .build();

        JwtEncoderParameters params = JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims);

        return jwtEncoder.encode(params).getTokenValue();
    }

}
