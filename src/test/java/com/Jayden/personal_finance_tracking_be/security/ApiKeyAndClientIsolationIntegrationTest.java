package com.Jayden.personal_finance_tracking_be.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.config.ApiKeyProperties;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.FinanceGroupRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupExpenseSplitRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.user.entity.User;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ApiKeyAndClientIsolationIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ApiKeyProperties apiKeyProperties;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private GroupExpenseSplitRepository splitRepository;
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private GroupMemberRepository groupMemberRepository;
    @Autowired private FinanceGroupRepository financeGroupRepository;
    @Autowired private MonthlyRevenueRepository monthlyRevenueRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private PaymentMethodRepository paymentMethodRepository;

    @BeforeEach
    void cleanDatabase() {
        splitRepository.deleteAll();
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
    void missingOrUnknownApiKey_returns401OnBothMobileAndDashboardRoutes() throws Exception {
        // Missing API key on public Mobile auth route -> 401
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "jayden@example.com",
                                "password", "password123"
                        ))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail", containsString("X-API-Key")));

        // Unknown API key on Mobile protected route -> 401
        mockMvc.perform(get("/api/v1/users/me")
                        .header("X-API-Key", "completely-unknown-key-123456"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid API key"));

        // Missing API key on Dashboard admin route -> 401
        mockMvc.perform(get("/api/v1/admin/analytics/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail", containsString("X-API-Key")));
    }

    @Test
    void crossClientApiKeyMixUse_returns403Forbidden() throws Exception {
        // Dashboard key attempting to call Mobile auth/register -> 403
        mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "mix@example.com",
                                "password", "password123",
                                "displayName", "Mix"
                        ))))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail", containsString("DASHBOARD")))
                .andExpect(jsonPath("$.detail", containsString("MOBILE")));

        // Dashboard key attempting to call Mobile protected endpoint -> 403
        mockMvc.perform(get("/api/v1/expenses")
                        .header("X-API-Key", apiKeyProperties.dashboardKey()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail", containsString("DASHBOARD")));

        // Mobile key attempting to call Dashboard admin endpoint -> 403
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("X-API-Key", apiKeyProperties.mobileKey()))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail", containsString("MOBILE")))
                .andExpect(jsonPath("$.detail", containsString("DASHBOARD")));

        // Valid Dashboard key on Dashboard route passes API key filter and reaches Bearer auth check (401)
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("X-API-Key", apiKeyProperties.dashboardKey()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void crossClientJwtTokenMixUse_returns403ForbiddenEvenWithMatchingApiKey() throws Exception {
        // Register a real Mobile user with Mobile API key
        MvcResult regRes = mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-API-Key", apiKeyProperties.mobileKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "clientguard@example.com",
                                "password", "password123",
                                "displayName", "Guard User"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(regRes.getResponse().getContentAsString());
        String mobileJwt = body.get("accessToken").asString();
        User savedUser = userRepository.findByEmailIgnoreCase("clientguard@example.com").orElseThrow();
        String dashboardJwt = jwtService.generateAccessToken(UserPrincipal.from(savedUser), ClientApp.DASHBOARD);

        // Mobile key + Mobile JWT succeeds on Mobile route
        mockMvc.perform(get("/api/v1/users/me")
                        .header("X-API-Key", apiKeyProperties.mobileKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mobileJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("clientguard@example.com"));

        // Dashboard key + Mobile JWT on Dashboard route -> 403 Forbidden (JWT client mismatch!)
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("X-API-Key", apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + mobileJwt))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail", containsString("MOBILE")))
                .andExpect(jsonPath("$.detail", containsString("DASHBOARD")));

        // Mobile key + Dashboard JWT on Mobile route -> 403 Forbidden (JWT client mismatch!)
        mockMvc.perform(get("/api/v1/users/me")
                        .header("X-API-Key", apiKeyProperties.mobileKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dashboardJwt))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail", containsString("DASHBOARD")))
                .andExpect(jsonPath("$.detail", containsString("MOBILE")));
    }

    @Test
    void actuatorHealthAndCorsPreflight_areExemptFromApiKey() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        mockMvc.perform(options("/api/v1/admin/analytics/overview")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,X-API-Key"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, containsString("X-API-Key")));
    }
}
