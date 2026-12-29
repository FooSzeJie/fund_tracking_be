package com.Jayden.personal_finance_tracking_be.bootstrap;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Jayden.personal_finance_tracking_be.auth.repository.RefreshTokenRepository;
import com.Jayden.personal_finance_tracking_be.category.entity.Category;
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.config.ApiKeyProperties;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.fixedexpense.repository.FixedExpenseApplicationRepository;
import com.Jayden.personal_finance_tracking_be.fixedexpense.repository.FixedExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.FinanceGroupRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupExpenseSplitRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.entity.PaymentMethod;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class BootstrapIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApiKeyProperties apiKeyProperties;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private GroupExpenseSplitRepository groupExpenseSplitRepository;

    @Autowired
    private FixedExpenseApplicationRepository fixedExpenseApplicationRepository;

    @Autowired
    private FixedExpenseRepository fixedExpenseRepository;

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

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .defaultRequest(get("/").header(apiKeyProperties.headerName(), apiKeyProperties.mobileKey()))
                .build();

        fixedExpenseApplicationRepository.deleteAll();
        fixedExpenseRepository.deleteAll();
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
    void bootstrap_loadsCompleteSnapshot_appliesFixedExpensesIdempotently_andIsolatesUsers() throws Exception {
        String tokenA = registerAndGetToken("usera@example.com", "User A");
        String tokenB = registerAndGetToken("userb@example.com", "User B");

        UUID fnbCategoryId = categoryRepository.findAll().stream()
                .filter(Category::isSystem)
                .findFirst()
                .orElseThrow()
                .getId();
        UUID cashPmId = paymentMethodRepository.findAll().stream()
                .filter(PaymentMethod::isSystem)
                .findFirst()
                .orElseThrow()
                .getId();

        // Set custom monthly revenue for 2026-12
        mockMvc.perform(put("/api/v1/monthly-revenues/2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 6500.00,
                                "note", "Year-end bonus"
                        ))))
                .andExpect(status().isOk());

        // Create a fixed expense (active) -> applies to 2026-12 on bootstrap
        mockMvc.perform(post("/api/v1/fixed-expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", fnbCategoryId,
                                "paymentMethodId", cashPmId,
                                "title", "Monthly Internet",
                                "amount", 129.00,
                                "currency", "MYR",
                                "dayOfMonth", 5,
                                "active", true
                        ))))
                .andExpect(status().isCreated());

        // Create a manual daily expense
        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "DAILY",
                                "categoryId", fnbCategoryId,
                                "paymentMethodId", cashPmId,
                                "amount", 22.50,
                                "currency", "MYR",
                                "expenseDate", "2026-12-20",
                                "title", "Lunch"
                        ))))
                .andExpect(status().isCreated());

        // Create a SHARED travel group + one group expense
        MvcResult groupRes = mockMvc.perform(post("/api/v1/groups")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Singapore Trip",
                                "mode", "SHARED",
                                "currency", "SGD",
                                "budgetAmount", 1000.00
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String groupId = objectMapper.readTree(groupRes.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "GROUP",
                                "groupId", groupId,
                                "categoryId", fnbCategoryId,
                                "paymentMethodId", cashPmId,
                                "amount", 50.00,
                                "currency", "SGD",
                                "exchangeRate", 3.30,
                                "expenseDate", "2026-12-21",
                                "title", "Marina Bay Dinner"
                        ))))
                .andExpect(status().isCreated());

        // First bootstrap for 2027-01 auto-applies Monthly Internet for 2027-01
        mockMvc.perform(get("/api/v1/bootstrap")
                        .param("month", "2026-12")
                        .param("applyMonth", "2027-01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.email").value("usera@example.com"))
                .andExpect(jsonPath("$.categories", notNullValue()))
                .andExpect(jsonPath("$.paymentMethods", notNullValue()))
                .andExpect(jsonPath("$.groups", hasSize(1)))
                .andExpect(jsonPath("$.groupExpenses", hasSize(1)))
                .andExpect(jsonPath("$.groupSettlements." + groupId + ".groupId").value(groupId))
                .andExpect(jsonPath("$.monthlyRevenue.yearMonth").value("2026-12"))
                .andExpect(jsonPath("$.monthlyRevenue.amount").value(6500.00))
                .andExpect(jsonPath("$.monthlyRevenue.isDefault").value(false))
                .andExpect(jsonPath("$.fixedExpenses", hasSize(1)))
                .andExpect(jsonPath("$.dailyExpenses", hasSize(3))) // Lunch + 2026-12 auto-apply + 2027-01 auto-apply
                .andExpect(jsonPath("$.exchangeRates.base").value("MYR"));

        // Second bootstrap with same applyMonth is idempotent (still 3 daily expenses, not 4)
        mockMvc.perform(get("/api/v1/bootstrap")
                        .param("month", "2026-12")
                        .param("applyMonth", "2027-01")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dailyExpenses", hasSize(3)));

        // Strict user isolation: User B gets empty personal records
        mockMvc.perform(get("/api/v1/bootstrap")
                        .param("month", "2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.email").value("userb@example.com"))
                .andExpect(jsonPath("$.groups", hasSize(0)))
                .andExpect(jsonPath("$.dailyExpenses", hasSize(0)))
                .andExpect(jsonPath("$.groupExpenses", hasSize(0)))
                .andExpect(jsonPath("$.fixedExpenses", hasSize(0)));
    }

    @Test
    void bootstrap_enforcesAuthApiKeyAndMonthValidation() throws Exception {
        mockMvc.perform(get("/api/v1/bootstrap"))
                .andExpect(status().isUnauthorized());

        String token = registerAndGetToken("check@example.com", "Check User");

        mockMvc.perform(get("/api/v1/bootstrap")
                        .header(apiKeyProperties.headerName(), apiKeyProperties.dashboardKey())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/bootstrap")
                        .param("month", "not-a-month")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    private String registerAndGetToken(String email, String displayName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "password123",
                                "displayName", displayName,
                                "baseCurrency", "MYR"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return json.get("accessToken").asString();
    }
}
