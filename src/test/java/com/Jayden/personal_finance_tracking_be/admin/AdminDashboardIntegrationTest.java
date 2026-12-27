package com.Jayden.personal_finance_tracking_be.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.config.ApiKeyProperties;
import com.Jayden.personal_finance_tracking_be.exchange.repository.ExchangeRateRepository;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.FinanceGroupRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupExpenseSplitRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.entity.PaymentMethod;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.ThemeMode;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.entity.UserRole;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class AdminDashboardIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ApiKeyProperties apiKeyProperties;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private GroupExpenseSplitRepository splitRepository;
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private GroupMemberRepository groupMemberRepository;
    @Autowired private FinanceGroupRepository financeGroupRepository;
    @Autowired private MonthlyRevenueRepository monthlyRevenueRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private PaymentMethodRepository paymentMethodRepository;
    @Autowired private ExchangeRateRepository exchangeRateRepository;

    private User superadmin;

    @BeforeEach
    void setUp() {
        splitRepository.deleteAll();
        expenseRepository.deleteAll();
        groupMemberRepository.deleteAll();
        financeGroupRepository.deleteAll();
        monthlyRevenueRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        categoryRepository.deleteAll(categoryRepository.findAll().stream().filter(c -> !c.isSystem()).toList());
        paymentMethodRepository.deleteAll(paymentMethodRepository.findAll().stream().filter(pm -> !pm.isSystem()).toList());
        userRepository.deleteAll();

        superadmin = userRepository.save(User.builder()
                .email("superadmin@financeadmin.my")
                .passwordHash(passwordEncoder.encode("SuperSecret123!"))
                .displayName("Jayden Admin")
                .baseCurrency("MYR")
                .defaultMonthlyRevenue(BigDecimal.ZERO)
                .themeMode(ThemeMode.DARK)
                .language("en")
                .role(UserRole.SUPERADMIN)
                .active(true)
                .build());
    }

    @Test
    void superadminAuthLifecycle_andNonAdminRejection() throws Exception {
        // Regular mobile user cannot sign into /api/v1/admin/auth/login -> 403
        mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-API-Key", apiKeyProperties.mobileKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "regular@example.com",
                                "password", "Password123!",
                                "displayName", "Regular User"
                        ))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/admin/auth/login")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "regular@example.com",
                                "password", "Password123!"
                        ))))
                .andExpect(status().isForbidden());

        // Superadmin logs in with Dashboard API key -> receives DASHBOARD JWT + refresh token
        MvcResult loginRes = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "superadmin@financeadmin.my",
                                "password", "SuperSecret123!"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.admin.email").value("superadmin@financeadmin.my"))
                .andExpect(jsonPath("$.admin.role").value("SUPERADMIN"))
                .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asString();
        String refreshToken = loginJson.get("refreshToken").asString();

        // GET /api/v1/admin/auth/me succeeds
        mockMvc.perform(get("/api/v1/admin/auth/me")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Jayden Admin"));

        // Refresh rotates tokens cleanly
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/admin/auth/refresh")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        JsonNode refreshedJson = objectMapper.readTree(refreshRes.getResponse().getContentAsString());
        String newAccessToken = refreshedJson.get("accessToken").asString();
        String newRefreshToken = refreshedJson.get("refreshToken").asString();

        // Logout revokes refresh token
        mockMvc.perform(post("/api/v1/admin/auth/logout")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", newRefreshToken))))
                .andExpect(status().isNoContent());

        // Revoked refresh token cannot be reused
        mockMvc.perform(post("/api/v1/admin/auth/refresh")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", newRefreshToken))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void liveAnalyticsAndAdminManagementEndpoints_workEndToEndWithRealData() throws Exception {
        // 1. Register mobile user and log real Daily + Travel Group expenses
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-API-Key", apiKeyProperties.mobileKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "alice.tan@example.com",
                                "password", "Password123!",
                                "displayName", "Alice Tan",
                                "baseCurrency", "MYR",
                                "defaultMonthlyRevenue", 5000.00
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode mobileAuth = objectMapper.readTree(regRes.getResponse().getContentAsString());
        String mobileJwt = mobileAuth.get("accessToken").asString();
        String mobileRefresh = mobileAuth.get("refreshToken").asString();
        String aliceId = mobileAuth.get("user").get("id").asString();

        Category fnb = categoryRepository.findAll().stream()
                .filter(c -> c.isSystem() && "Food & Beverage".equals(c.getName()))
                .findFirst().orElseThrow();
        PaymentMethod tng = paymentMethodRepository.findAll().stream()
                .filter(pm -> pm.isSystem() && "TNG".equals(pm.getName()))
                .findFirst().orElseThrow();
        PaymentMethod credit = paymentMethodRepository.findAll().stream()
                .filter(pm -> pm.isSystem() && "Credit Card".equals(pm.getName()))
                .findFirst().orElseThrow();

        LocalDate today = LocalDate.now();
        String currentMonth = YearMonth.from(today).toString();

        // Log DAILY expense (MYR 250.00)
        mockMvc.perform(post("/api/v1/expenses")
                        .header("X-API-Key", apiKeyProperties.mobileKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mobileJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "DAILY",
                                "categoryId", fnb.getId(),
                                "paymentMethodId", tng.getId(),
                                "amount", 250.00,
                                "currency", "MYR",
                                "expenseDate", today.toString(),
                                "title", "Weekly groceries"
                        ))))
                .andExpect(status().isCreated());

        // Create SHARED Travel Group in SGD and log SGD 100 expense (MYR 330.00)
        MvcResult groupRes = mockMvc.perform(post("/api/v1/groups")
                        .header("X-API-Key", apiKeyProperties.mobileKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mobileJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "SG Trip",
                                "mode", "SHARED",
                                "currency", "SGD",
                                "budgetAmount", 500.00
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String groupId = objectMapper.readTree(groupRes.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(post("/api/v1/expenses")
                        .header("X-API-Key", apiKeyProperties.mobileKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mobileJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "GROUP",
                                "groupId", groupId,
                                "categoryId", fnb.getId(),
                                "paymentMethodId", credit.getId(),
                                "amount", 100.00,
                                "currency", "SGD",
                                "exchangeRate", 3.30,
                                "expenseDate", today.toString(),
                                "title", "Marina Bay dinner"
                        ))))
                .andExpect(status().isCreated());

        // 2. Superadmin signs in and fetches live overview
        String adminJwt = loginSuperadmin();

        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .param("month", currentMonth)
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSyntheticPreview").value(false))
                .andExpect(jsonPath("$.month").value(currentMonth))
                .andExpect(jsonPath("$.kpis.mau").value(1))
                .andExpect(jsonPath("$.kpis.dailyEntries").value(1))
                .andExpect(jsonPath("$.kpis.dailyVolumeMyr").value(250.0))
                .andExpect(jsonPath("$.kpis.travelVolumeMyr").value(330.0))
                .andExpect(jsonPath("$.kpis.activeGroups").value(1))
                .andExpect(jsonPath("$.kpis.sharedGroups").value(1))
                .andExpect(jsonPath("$.users.length()").value(1))
                .andExpect(jsonPath("$.users[0].displayName").value("Alice Tan"))
                .andExpect(jsonPath("$.users[0].maskedEmail").value("al***@example.com"))
                .andExpect(jsonPath("$.users[0].maskedEmail", not(containsString("alice.tan"))))
                .andExpect(jsonPath("$.fxCorridors[*].fromCurrency", hasItem("SGD")))
                .andExpect(jsonPath("$.trajectory.length()").value(6));

        // 3. Superadmin updates Alice and sets her INACTIVE -> revokes Mobile sessions immediately
        mockMvc.perform(patch("/api/v1/admin/users/" + aliceId)
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "displayName", "Alice Tan Updated",
                                "status", "INACTIVE",
                                "language", "zh"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Alice Tan Updated"))
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.language").value("zh"));

        // Alice's existing mobile JWT and refresh token are immediately rejected (401)
        mockMvc.perform(get("/api/v1/users/me")
                        .header("X-API-Key", apiKeyProperties.mobileKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mobileJwt))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-API-Key", apiKeyProperties.mobileKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", mobileRefresh))))
                .andExpect(status().isUnauthorized());

        // 4. Superadmin upserts & deletes a custom exchange rate (AUD -> MYR)
        mockMvc.perform(put("/api/v1/admin/exchange-rates")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fromCurrency", "AUD",
                                "toCurrency", "MYR",
                                "rate", 2.95
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fromCurrency").value("AUD"))
                .andExpect(jsonPath("$.toCurrency").value("MYR"));

        mockMvc.perform(get("/api/v1/admin/exchange-rates")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", greaterThan(5)));

        mockMvc.perform(delete("/api/v1/admin/exchange-rates/AUD/MYR")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt))
                .andExpect(status().isNoContent());

        assertThat(exchangeRateRepository.findByFromCurrencyAndToCurrency("AUD", "MYR")).isEmpty();
        assertThat(UUID.fromString(aliceId)).isNotNull();
    }

    private String loginSuperadmin() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/admin/auth/login")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", superadmin.getEmail(),
                                "password", "SuperSecret123!"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asString();
    }
}
