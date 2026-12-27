package com.Jayden.personal_finance_tracking_be.security;

import com.Jayden.personal_finance_tracking_be.config.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class JwtService {

    private static final String TOKEN_TYPE_CLAIM = "type";
    private static final String ACCESS_TOKEN_TYPE = "access";
    private static final String EMAIL_CLAIM = "email";
    private static final String CLIENT_CLAIM = "client";
    private static final int REFRESH_TOKEN_BYTE_LENGTH = 32;

    private final SecureRandom secureRandom = new SecureRandom();
    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;
    private final JwtProperties jwtProperties;
    private final Clock clock;

    public String generateAccessToken(UserPrincipal principal) {
        return generateAccessToken(principal, ClientApp.MOBILE);
    }

    public String generateAccessToken(UserPrincipal principal, ClientApp clientApp) {
        ClientApp resolvedClient = clientApp != null ? clientApp : ClientApp.MOBILE;
        Instant now = clock.instant();
        Instant expiresAt = now.plus(jwtProperties.accessTokenExpiration());

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256)
                .type("JWT")
                .build();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .subject(principal.getId().toString())
                .id(UUID.randomUUID().toString())
                .claim(EMAIL_CLAIM, principal.getEmail())
                .claim(TOKEN_TYPE_CLAIM, ACCESS_TOKEN_TYPE)
                .claim(CLIENT_CLAIM, resolvedClient.name())
                .build();

        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public AccessTokenClaims parseAccessToken(String token) {
        Jwt jwt = jwtDecoder.decode(token);

        String tokenType = jwt.getClaimAsString(TOKEN_TYPE_CLAIM);
        if (!ACCESS_TOKEN_TYPE.equals(tokenType)) {
            throw new JwtException("Invalid token type");
        }

        String rawClient = jwt.getClaimAsString(CLIENT_CLAIM);
        if (rawClient == null || rawClient.isBlank()) {
            throw new JwtException("Missing client claim");
        }
        ClientApp clientApp;
        try {
            clientApp = ClientApp.valueOf(rawClient.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Invalid client claim", ex);
        }

        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new JwtException("Missing subject claim");
        }

        UUID userId;
        try {
            userId = UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Invalid subject UUID", ex);
        }

        return new AccessTokenClaims(
                userId,
                jwt.getClaimAsString(EMAIL_CLAIM),
                clientApp,
                jwt.getExpiresAt()
        );
    }

    public long getAccessTokenExpiresInSeconds() {
        return jwtProperties.accessTokenExpiration().toSeconds();
    }

    public Instant calculateRefreshTokenExpiry() {
        return clock.instant().plus(jwtProperties.refreshTokenExpiration());
    }

    public String generateOpaqueRefreshToken() {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hashRefreshToken(String rawRefreshToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawRefreshToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    public record AccessTokenClaims(UUID userId, String email, ClientApp clientApp, Instant expiresAt) {
    }
}
