package com.Jayden.personal_finance_tracking_be.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Jayden.personal_finance_tracking_be.auth.entity.RefreshToken;
import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.config.ApiKeyProperties;
import com.Jayden.personal_finance_tracking_be.config.JwtProperties;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.FinanceGroupRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupExpenseSplitRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.security.JwtService;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class AuthAndUserIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApiKeyProperties apiKeyProperties;

    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private GroupExpenseSplitRepository groupExpenseSplitRepository;

    @Autowired
    private ExpenseRepository expenseRepository;

    @Autowired
    private GroupMemberRepository groupMemberRepository;

    @Autowired
    private FinanceGroupRepository financeGroupRepository;

    @Autowired
    private MonthlyRevenueRepository monthlyRevenueRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private PaymentMethodRepository paymentMethodRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtProperties jwtProperties;

    @BeforeEach
    void cleanDatabase() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .defaultRequest(get("/").header(apiKeyProperties.headerName(), apiKeyProperties.mobileKey()))
                .build();
        groupExpenseSplitRepository.deleteAll();
        expenseRepository.deleteAll();
        groupMemberRepository.deleteAll();
        financeGroupRepository.deleteAll();
        monthlyRevenueRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        categoryRepository.deleteAll(categoryRepository.findAll().stream().filter(c -> !c.isSystem()).toList());
        paymentMethodRepository.deleteAll(paymentMethodRepository.findAll().stream().filter(pm -> !pm.isSystem()).toList());
        userRepository.deleteAll();
    }

    @Test
    void register_createsUserWithDefaultsAndHashedCredentialsAndTokens() throws Exception {
        Map<String, Object> payload = Map.of(
                "email", "  Jayden@Example.com ",
                "password", "password123",
                "displayName", "Jayden"
        );

        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.refreshToken", notNullValue()))
                .andExpect(jsonPath("$.user.id", notNullValue()))
                .andExpect(jsonPath("$.user.email").value("jayden@example.com"))
                .andExpect(jsonPath("$.user.displayName").value("Jayden"))
                .andExpect(jsonPath("$.user.baseCurrency").value("MYR"))
                .andExpect(jsonPath("$.user.defaultMonthlyRevenue").value(0.00))
                .andExpect(jsonPath("$.user.themeMode").value("SYSTEM"))
                .andExpect(jsonPath("$.user.language").value("en"))
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        String rawRefreshToken = body.get("refreshToken").asString();

        User savedUser = userRepository.findByEmailIgnoreCase("jayden@example.com").orElseThrow();
        assertThat(savedUser.getPasswordHash()).isNotEqualTo("password123");
        assertThat(passwordEncoder.matches("password123", savedUser.getPasswordHash())).isTrue();

        RefreshToken storedToken = refreshTokenRepository
                .findByTokenHash(jwtService.hashRefreshToken(rawRefreshToken))
                .orElseThrow();
        assertThat(storedToken.getTokenHash()).isNotEqualTo(rawRefreshToken);
        assertThat(storedToken.getRevokedAt()).isNull();
    }

    @Test
    void register_withCustomPreferencesAndDuplicateEmailConflict() throws Exception {
        Map<String, Object> payload = Map.of(
                "email", "alice@example.com",
                "password", "secret99",
                "displayName", "Alice",
                "baseCurrency", "sgd",
                "defaultMonthlyRevenue", 5800.50,
                "themeMode", "DARK",
                "language", "zh"
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.baseCurrency").value("SGD"))
                .andExpect(jsonPath("$.user.defaultMonthlyRevenue").value(5800.50))
                .andExpect(jsonPath("$.user.themeMode").value("DARK"))
                .andExpect(jsonPath("$.user.language").value("zh"));

        Map<String, Object> duplicate = Map.of(
                "email", "ALICE@EXAMPLE.COM",
                "password", "anotherPass",
                "displayName", "Alice Clone"
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicate)))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.instance").value("/api/v1/auth/register"));
    }

    @Test
    void register_validationFailure_returnsRfc7807ProblemDetailWithErrors() throws Exception {
        Map<String, Object> invalid = Map.of(
                "email", "not-an-email",
                "password", "123",
                "displayName", "   ",
                "baseCurrency", "MY",
                "defaultMonthlyRevenue", -10,
                "language", "fr"
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.email", notNullValue()))
                .andExpect(jsonPath("$.errors.password", notNullValue()))
                .andExpect(jsonPath("$.errors.displayName", notNullValue()))
                .andExpect(jsonPath("$.errors.baseCurrency", notNullValue()))
                .andExpect(jsonPath("$.errors.defaultMonthlyRevenue", notNullValue()))
                .andExpect(jsonPath("$.errors.language", notNullValue()));
    }

    @Test
    void login_validAndInvalidCredentials() throws Exception {
        registerUser("jayden@example.com", "password123", "Jayden");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "JAYDEN@example.com",
                                "password", "password123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.refreshToken", notNullValue()))
                .andExpect(jsonPath("$.user.email").value("jayden@example.com"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "jayden@example.com",
                                "password", "wrong-password"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "unknown@example.com",
                                "password", "password123"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }

    @Test
    void protectedEndpoints_enforceBearerAuthorizationAndIsolateUsers() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        JsonNode userA = registerUser("usera@example.com", "password123", "User A");
        JsonNode userB = registerUser("userb@example.com", "password123", "User B");

        String tokenA = userA.get("accessToken").asString();
        String tokenB = userB.get("accessToken").asString();

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("usera@example.com"))
                .andExpect(jsonPath("$.displayName").value("User A"));

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("userb@example.com"))
                .andExpect(jsonPath("$.displayName").value("User B"));

        // Verify expired access token is rejected
        Instant past = Instant.now().minusSeconds(3600);
        String expiredAccessToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),
                JwtClaimsSet.builder()
                        .issuer(jwtProperties.issuer())
                        .issuedAt(past.minusSeconds(60))
                        .expiresAt(past)
                        .subject(userA.get("user").get("id").asString())
                        .claim("email", "usera@example.com")
                        .claim("type", "access")
                        .claim("client", "MOBILE")
                        .build()
        )).getTokenValue();

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredAccessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void patchUserMe_supportsPartialUpdatesAndValidatesInput() throws Exception {
        JsonNode registered = registerUser("jayden@example.com", "password123", "Jayden");
        String accessToken = registered.get("accessToken").asString();

        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "displayName", "Jayden Foo",
                                "baseCurrency", "usd",
                                "defaultMonthlyRevenue", 6200.75,
                                "themeMode", "DARK",
                                "language", "zh"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Jayden Foo"))
                .andExpect(jsonPath("$.baseCurrency").value("USD"))
                .andExpect(jsonPath("$.defaultMonthlyRevenue").value(6200.75))
                .andExpect(jsonPath("$.themeMode").value("DARK"))
                .andExpect(jsonPath("$.language").value("zh"));

        // Partial update keeps unchanged fields intact
        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("themeMode", "LIGHT"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Jayden Foo"))
                .andExpect(jsonPath("$.baseCurrency").value("USD"))
                .andExpect(jsonPath("$.defaultMonthlyRevenue").value(6200.75))
                .andExpect(jsonPath("$.themeMode").value("LIGHT"))
                .andExpect(jsonPath("$.language").value("zh"));

        // Blank displayName rejected
        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("displayName", "   "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("displayName")));
    }

    @Test
    void refresh_rotatesTokenAndDetectsTokenReuse() throws Exception {
        JsonNode initial = registerUser("rotate@example.com", "password123", "Rotate User");
        String firstRefreshToken = initial.get("refreshToken").asString();

        MvcResult rotatedResult = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", firstRefreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.refreshToken", not(firstRefreshToken)))
                .andReturn();

        JsonNode rotatedBody = objectMapper.readTree(rotatedResult.getResponse().getContentAsString());
        String secondRefreshToken = rotatedBody.get("refreshToken").asString();

        // Replaying the already-rotated first token must fail AND revoke all active sessions for safety
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", firstRefreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail", containsString("revoked")));

        // The second token must now also be revoked due to reuse detection
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", secondRefreshToken))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_rejectsExpiredRefreshToken() throws Exception {
        JsonNode initial = registerUser("expired@example.com", "password123", "Expired User");
        String rawRefreshToken = initial.get("refreshToken").asString();

        RefreshToken entity = refreshTokenRepository
                .findByTokenHash(jwtService.hashRefreshToken(rawRefreshToken))
                .orElseThrow();
        entity.setExpiresAt(Instant.now().minusSeconds(60));
        refreshTokenRepository.save(entity);

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", rawRefreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail", containsString("expired")));
    }

    @Test
    void logout_revokesSingleOrAllSessionsAndBlocksCrossUserRevocation() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isUnauthorized());

        JsonNode session1 = registerUser("logout@example.com", "password123", "Logout User");
        JsonNode otherUser = registerUser("other@example.com", "password123", "Other User");

        // Cross-user revocation is forbidden
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session1.get("accessToken").asString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "refreshToken", otherUser.get("refreshToken").asString()
                        ))))
                .andExpect(status().isForbidden());

        // Revoke only session1's refresh token
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session1.get("accessToken").asString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "refreshToken", session1.get("refreshToken").asString()
                        ))))
                .andExpect(status().isNoContent());

        // Session1 cannot refresh anymore
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "refreshToken", session1.get("refreshToken").asString()
                        ))))
                .andExpect(status().isUnauthorized());

        // Wait: because replaying session1 above triggered reuse detection (revoking all sessions for logout@example.com),
        // let's create two fresh sessions to verify single-session revocation leaves session2 active, then empty-body logout revokes all!
        JsonNode fresh1 = loginUser("logout@example.com", "password123");
        JsonNode fresh2 = loginUser("logout@example.com", "password123");

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fresh1.get("accessToken").asString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "refreshToken", fresh1.get("refreshToken").asString()
                        ))))
                .andExpect(status().isNoContent());

        // fresh2 still works
        MvcResult fresh2Rotated = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "refreshToken", fresh2.get("refreshToken").asString()
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String fresh2NextToken = objectMapper.readTree(fresh2Rotated.getResponse().getContentAsString())
                .get("refreshToken").asString();

        // Logout with no body revokes all active sessions for the user
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + fresh2.get("accessToken").asString()))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", fresh2NextToken))))
                .andExpect(status().isUnauthorized());

        // Other user's session was never affected
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "refreshToken", otherUser.get("refreshToken").asString()
                        ))))
                .andExpect(status().isOk());
    }

    private JsonNode registerUser(String email, String password, String displayName) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password,
                                "displayName", displayName
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode loginUser(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
