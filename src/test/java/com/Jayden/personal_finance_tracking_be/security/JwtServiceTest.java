package com.Jayden.personal_finance_tracking_be.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.Jayden.personal_finance_tracking_be.config.JwtProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class JwtServiceTest {

    private static final String SECRET = "unit-test-hs256-signing-secret-with-at-least-32-bytes-123456";
    private static final String ISSUER = "pft-unit-test";

    private JwtEncoder jwtEncoder;
    private JwtDecoder jwtDecoder;
    private JwtProperties jwtProperties;
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        SecretKey key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        jwtEncoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
        jwtDecoder = decoder;

        jwtProperties = new JwtProperties(SECRET, ISSUER, Duration.ofMinutes(15), Duration.ofDays(7));
        jwtService = new JwtService(jwtEncoder, jwtDecoder, jwtProperties, Clock.systemUTC());
    }

    @Test
    void generateAndParseAccessToken_returnsExpectedClaims() {
        UUID userId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(userId, "jayden@example.com", "hash", "Jayden");

        String token = jwtService.generateAccessToken(principal);
        JwtService.AccessTokenClaims claims = jwtService.parseAccessToken(token);

        assertThat(claims.userId()).isEqualTo(userId);
        assertThat(claims.email()).isEqualTo("jayden@example.com");
        assertThat(claims.clientApp()).isEqualTo(ClientApp.MOBILE);
        assertThat(claims.expiresAt()).isAfter(Instant.now());

        String dashboardToken = jwtService.generateAccessToken(principal, ClientApp.DASHBOARD);
        JwtService.AccessTokenClaims dashboardClaims = jwtService.parseAccessToken(dashboardToken);
        assertThat(dashboardClaims.clientApp()).isEqualTo(ClientApp.DASHBOARD);
    }

    @Test
    void parseAccessToken_rejectsExpiredToken() {
        Instant past = Instant.now().minus(Duration.ofMinutes(30));
        Clock pastClock = Clock.fixed(past, ZoneOffset.UTC);
        JwtService pastJwtService = new JwtService(jwtEncoder, jwtDecoder, jwtProperties, pastClock);

        UserPrincipal principal = new UserPrincipal(UUID.randomUUID(), "jayden@example.com", "hash", "Jayden");
        String expiredToken = pastJwtService.generateAccessToken(principal);

        assertThatThrownBy(() -> jwtService.parseAccessToken(expiredToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void parseAccessToken_rejectsWrongTokenType() {
        Instant now = Instant.now();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .subject(UUID.randomUUID().toString())
                .claim("type", "refresh")
                .build();
        String nonAccessToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        assertThatThrownBy(() -> jwtService.parseAccessToken(nonAccessToken))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("Invalid token type");
    }

    @Test
    void parseAccessToken_rejectsMissingOrInvalidClientClaim() {
        Instant now = Instant.now();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        JwtClaimsSet missingClient = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .subject(UUID.randomUUID().toString())
                .claim("type", "access")
                .build();
        String tokenWithoutClient = jwtEncoder.encode(JwtEncoderParameters.from(header, missingClient)).getTokenValue();

        assertThatThrownBy(() -> jwtService.parseAccessToken(tokenWithoutClient))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("Missing client claim");
    }

    @Test
    void opaqueRefreshTokenAndHash_areSecureAndDeterministic() {
        String raw1 = jwtService.generateOpaqueRefreshToken();
        String raw2 = jwtService.generateOpaqueRefreshToken();

        assertThat(raw1).isNotEqualTo(raw2);
        assertThat(raw1.length()).isGreaterThanOrEqualTo(43);

        String hash1 = jwtService.hashRefreshToken(raw1);
        String hash1Repeat = jwtService.hashRefreshToken(raw1);

        assertThat(hash1).hasSize(64).isEqualTo(hash1Repeat).isNotEqualTo(raw1);
    }
}
