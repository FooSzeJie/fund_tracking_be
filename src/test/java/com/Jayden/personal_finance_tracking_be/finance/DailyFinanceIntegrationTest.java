package com.Jayden.personal_finance_tracking_be.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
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
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.FinanceGroupRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupExpenseSplitRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.entity.PaymentMethod;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.util.List;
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
class DailyFinanceIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private ApiKeyProperties apiKeyProperties;
    private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private GroupExpenseSplitRepository splitRepository;
    @Autowired private ExpenseRepository expenseRepository;
    @Autowired private GroupMemberRepository groupMemberRepository;
    @Autowired private FinanceGroupRepository financeGroupRepository;
    @Autowired private MonthlyRevenueRepository monthlyRevenueRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private PaymentMethodRepository paymentMethodRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void cleanUserOwnedData() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .defaultRequest(get("/").header(apiKeyProperties.headerName(), apiKeyProperties.mobileKey()))
                .build();
        splitRepository.deleteAll();
        expenseRepository.deleteAll();
        groupMemberRepository.deleteAll();
        financeGroupRepository.deleteAll();
        monthlyRevenueRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        List<Category> customCategories = categoryRepository.findAll().stream()
                .filter(c -> !c.isSystem())
                .toList();
        categoryRepository.deleteAll(customCategories);
        List<PaymentMethod> customMethods = paymentMethodRepository.findAll().stream()
                .filter(pm -> !pm.isSystem())
                .toList();
        paymentMethodRepository.deleteAll(customMethods);
        userRepository.deleteAll();
    }

    @Test
    void monthlyRevenue_fallbackOverrideAndReset() throws Exception {
        String token = registerAndGetToken("rev@example.com", "Jayden", "MYR", 5000.00);

        // Fallback to user's defaultMonthlyRevenue
        mockMvc.perform(get("/api/v1/monthly-revenues/2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.yearMonth").value("2026-12"))
                .andExpect(jsonPath("$.amount").value(5000.00))
                .andExpect(jsonPath("$.currency").value("MYR"))
                .andExpect(jsonPath("$.isDefault").value(true));

        // Override for 2026-12
        mockMvc.perform(put("/api/v1/monthly-revenues/2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 5800.00,
                                "note", "Salary + December bonus"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(5800.00))
                .andExpect(jsonPath("$.isDefault").value(false))
                .andExpect(jsonPath("$.note").value("Salary + December bonus"));

        // Re-read returns override
        mockMvc.perform(get("/api/v1/monthly-revenues/2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(5800.00))
                .andExpect(jsonPath("$.isDefault").value(false));

        // Delete override reverts to default
        mockMvc.perform(delete("/api/v1/monthly-revenues/2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/monthly-revenues/2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(5000.00))
                .andExpect(jsonPath("$.isDefault").value(true));

        // Invalid month format rejected
        mockMvc.perform(get("/api/v1/monthly-revenues/2026-13")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void categoriesAndPaymentMethods_crudSystemProtectionIsolationAndSoftArchive() throws Exception {
        String tokenA = registerAndGetToken("usera@example.com", "User A", "MYR", 5000.00);
        String tokenB = registerAndGetToken("userb@example.com", "User B", "MYR", 5000.00);

        // Seeded defaults visible
        MvcResult catListRes = mockMvc.perform(get("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[*].name", hasItem("Food & Beverage")))
                .andReturn();
        JsonNode systemCat = objectMapper.readTree(catListRes.getResponse().getContentAsString()).get(0);
        String systemCatId = systemCat.get("id").asString();

        MvcResult pmListRes = mockMvc.perform(get("/api/v1/payment-methods")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[*].name", hasItem("TNG")))
                .andReturn();
        JsonNode systemPm = objectMapper.readTree(pmListRes.getResponse().getContentAsString()).get(0);
        String systemPmId = systemPm.get("id").asString();

        // System defaults are read-only
        mockMvc.perform(patch("/api/v1/categories/" + systemCatId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Hacked"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/payment-methods/" + systemPmId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isForbidden());

        // Create custom category & custom payment method
        MvcResult customCatRes = mockMvc.perform(post("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Pet Supplies",
                                "icon", "pets",
                                "color", "#10B981"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Pet Supplies"))
                .andExpect(jsonPath("$.isSystem").value(false))
                .andReturn();
        String customCatId = objectMapper.readTree(customCatRes.getResponse().getContentAsString()).get("id").asString();

        // Duplicate name rejected (409)
        mockMvc.perform(post("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "pet supplies"))))
                .andExpect(status().isConflict());

        // User B cannot see or edit User A's custom category
        mockMvc.perform(patch("/api/v1/categories/" + customCatId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Stolen"))))
                .andExpect(status().isNotFound());

        MvcResult customPmRes = mockMvc.perform(post("/api/v1/payment-methods")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "GrabPay",
                                "icon", "wallet"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("GrabPay"))
                .andReturn();
        String customPmId = objectMapper.readTree(customPmRes.getResponse().getContentAsString()).get("id").asString();

        // Record an expense using both custom category and custom payment method
        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "DAILY",
                                "categoryId", customCatId,
                                "paymentMethodId", customPmId,
                                "amount", 45.00,
                                "currency", "MYR",
                                "expenseDate", "2026-12-24",
                                "note", "Cat food"
                        ))))
                .andExpect(status().isCreated());

        // Deleting a referenced category or payment method soft-archives instead of failing FK
        mockMvc.perform(delete("/api/v1/categories/" + customCatId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        mockMvc.perform(delete("/api/v1/payment-methods/" + customPmId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        Category archivedCat = categoryRepository.findById(UUID.fromString(customCatId)).orElseThrow();
        PaymentMethod archivedPm = paymentMethodRepository.findById(UUID.fromString(customPmId)).orElseThrow();
        assertThat(archivedCat.isArchived()).isTrue();
        assertThat(archivedPm.isArchived()).isTrue();

        // Active listing hides archived; includeArchived=true includes them
        mockMvc.perform(get("/api/v1/categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)));

        mockMvc.perform(get("/api/v1/categories?includeArchived=true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(8)));
    }

    @Test
    void dailyExpensesAndMonthlyReport_strictlySeparateGroupExpensesAndSupportDrillDown() throws Exception {
        String tokenA = registerAndGetToken("report@example.com", "Jayden", "MYR", 5000.00);
        String tokenB = registerAndGetToken("other@example.com", "Other", "MYR", 4000.00);

        String fnbId = findSystemCategoryId("Food & Beverage");
        String gameId = findSystemCategoryId("Game");
        String tngId = findSystemPaymentMethodId("TNG");
        String cardId = findSystemPaymentMethodId("Credit Card");

        // Set December revenue override to 5800.00
        mockMvc.perform(put("/api/v1/monthly-revenues/2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 5800.00,
                                "note", "Year-end bonus"
                        ))))
                .andExpect(status().isOk());

        // Record two DAILY expenses in 2026-12 and one in 2026-11
        MvcResult exp1Res = mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "DAILY",
                                "categoryId", fnbId,
                                "paymentMethodId", tngId,
                                "amount", 18.50,
                                "currency", "MYR",
                                "expenseDate", "2026-12-24",
                                "title", "Chicken rice & iced tea",
                                "note", "Lunch near office"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.baseAmount").value(18.50))
                .andExpect(jsonPath("$.title").value("Chicken rice & iced tea"))
                .andExpect(jsonPath("$.note").value("Lunch near office"))
                .andExpect(jsonPath("$.groupId").doesNotExist())
                .andReturn();
        String exp1Id = objectMapper.readTree(exp1Res.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "DAILY",
                                "categoryId", gameId,
                                "paymentMethodId", cardId,
                                "amount", 240.00,
                                "currency", "MYR",
                                "expenseDate", "2026-12-10",
                                "note", "PS5 Game"
                        ))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "DAILY",
                                "categoryId", fnbId,
                                "paymentMethodId", tngId,
                                "amount", 100.00,
                                "currency", "MYR",
                                "expenseDate", "2026-11-15",
                                "note", "November dinner"
                        ))))
                .andExpect(status().isCreated());

        // Create a Travel Group and record a LARGE GROUP expense in 2026-12 (must NOT affect Monthly View!)
        MvcResult grpRes = mockMvc.perform(post("/api/v1/groups")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Singapore Trip",
                                "mode", "PERSONAL",
                                "currency", "SGD",
                                "budgetAmount", 1000.00
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String groupId = objectMapper.readTree(grpRes.getResponse().getContentAsString()).get("id").asString();

        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "GROUP",
                                "groupId", groupId,
                                "categoryId", fnbId,
                                "paymentMethodId", cardId,
                                "amount", 300.00,
                                "currency", "SGD",
                                "exchangeRate", 3.30,
                                "expenseDate", "2026-12-20",
                                "note", "Marina Bay dinner"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.baseAmount").value(990.00))
                .andExpect(jsonPath("$.groupAmount").value(300.00));

        // Monthly Summary for 2026-12: ONLY DAILY expenses (18.50 + 240.00 = 258.50), NOT the 990.00 group expense!
        mockMvc.perform(get("/api/v1/reports/monthly-summary?month=2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-12"))
                .andExpect(jsonPath("$.currency").value("MYR"))
                .andExpect(jsonPath("$.monthlyRevenue").value(5800.00))
                .andExpect(jsonPath("$.isDefaultRevenue").value(false))
                .andExpect(jsonPath("$.totalSpending").value(258.50))
                .andExpect(jsonPath("$.totalSaved").value(5541.50))
                .andExpect(jsonPath("$.savingsRate").value(95.54))
                .andExpect(jsonPath("$.spendingByCategory", hasSize(2)))
                .andExpect(jsonPath("$.spendingByCategory[0].categoryName").value("Game"))
                .andExpect(jsonPath("$.spendingByCategory[0].totalAmount").value(240.00))
                .andExpect(jsonPath("$.spendingByCategory[1].categoryName").value("Food & Beverage"))
                .andExpect(jsonPath("$.spendingByCategory[1].totalAmount").value(18.50));

        // Tap-category drill-down for Food & Beverage in 2026-12
        mockMvc.perform(get("/api/v1/reports/monthly-summary/categories/" + fnbId + "?month=2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryName").value("Food & Beverage"))
                .andExpect(jsonPath("$.totalAmount").value(18.50))
                .andExpect(jsonPath("$.expenses", hasSize(1)))
                .andExpect(jsonPath("$.expenses[0].paymentMethodName").value("TNG"))
                .andExpect(jsonPath("$.expenses[0].title").value("Chicken rice & iced tea"))
                .andExpect(jsonPath("$.expenses[0].note").value("Lunch near office"));

        // Multi-month trends (2 months ending 2026-12: Nov uses default 5000, Dec uses override 5800)
        mockMvc.perform(get("/api/v1/reports/monthly-trends?months=2&endMonth=2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("MYR"))
                .andExpect(jsonPath("$.points", hasSize(2)))
                .andExpect(jsonPath("$.points[0].month").value("2026-11"))
                .andExpect(jsonPath("$.points[0].monthlyRevenue").value(5000.00))
                .andExpect(jsonPath("$.points[0].isDefaultRevenue").value(true))
                .andExpect(jsonPath("$.points[0].totalSpending").value(100.00))
                .andExpect(jsonPath("$.points[1].month").value("2026-12"))
                .andExpect(jsonPath("$.points[1].monthlyRevenue").value(5800.00))
                .andExpect(jsonPath("$.points[1].isDefaultRevenue").value(false))
                .andExpect(jsonPath("$.points[1].totalSpending").value(258.50));

        // User B cannot view or update User A's daily expense
        mockMvc.perform(get("/api/v1/expenses/" + exp1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Filter expenses by usageMode=DAILY & month=2026-12 & categoryId
        mockMvc.perform(get("/api/v1/expenses?usageMode=DAILY&month=2026-12&categoryId=" + fnbId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalElements").value(1));

        // Update and delete daily expense
        mockMvc.perform(put("/api/v1/expenses/" + exp1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "DAILY",
                                "categoryId", fnbId,
                                "paymentMethodId", tngId,
                                "amount", 22.00,
                                "currency", "MYR",
                                "expenseDate", "2026-12-24",
                                "title", "Updated lunch",
                                "note", "Updated meal"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(22.00))
                .andExpect(jsonPath("$.title").value("Updated lunch"))
                .andExpect(jsonPath("$.note").value("Updated meal"));

        mockMvc.perform(delete("/api/v1/expenses/" + exp1Id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isNoContent());

        // Invalid DAILY expense with groupId rejected (400)
        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "DAILY",
                                "groupId", groupId,
                                "categoryId", fnbId,
                                "paymentMethodId", tngId,
                                "amount", 10.00,
                                "expenseDate", "2026-12-24"
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", notNullValue()));
    }

    @Test
    void updateDefaultMonthlyRevenue_preservesPastMonthsAtOldDefault() throws Exception {
        String token = registerAndGetToken("revkeep@example.com", "Jayden", "MYR", 5000.00);
        String fnbId = findSystemCategoryId("Food & Beverage");
        String tngId = findSystemPaymentMethodId("TNG");

        // Record an expense in a past month (2 months before current UTC month)
        java.time.YearMonth currentMonth = java.time.YearMonth.now(java.time.ZoneOffset.UTC);
        java.time.YearMonth pastMonth = currentMonth.minusMonths(2);
        java.time.LocalDate pastDate = pastMonth.atDay(15);

        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "DAILY",
                                "categoryId", fnbId,
                                "paymentMethodId", tngId,
                                "amount", 50.00,
                                "currency", "MYR",
                                "expenseDate", pastDate.toString(),
                                "note", "Past month lunch"
                        ))))
                .andExpect(status().isCreated());

        // Change default monthly revenue from 5000 -> 6500
        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "defaultMonthlyRevenue", 6500.00
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultMonthlyRevenue").value(6500.00));

        // Past month stays preserved at 5000.00
        mockMvc.perform(get("/api/v1/monthly-revenues/" + pastMonth)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(5000.00))
                .andExpect(jsonPath("$.isDefault").value(false));

        // Current month uses the new default 6500.00
        mockMvc.perform(get("/api/v1/monthly-revenues/" + currentMonth)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(6500.00))
                .andExpect(jsonPath("$.isDefault").value(true));
    }

    private String registerAndGetToken(
            String email,
            String displayName,
            String baseCurrency,
            double defaultMonthlyRevenue
    ) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "password123",
                                "displayName", displayName,
                                "baseCurrency", baseCurrency,
                                "defaultMonthlyRevenue", defaultMonthlyRevenue
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asString();
    }

    private String findSystemCategoryId(String name) {
        return categoryRepository.findAll().stream()
                .filter(c -> c.isSystem() && c.getName().equals(name))
                .findFirst()
                .orElseThrow()
                .getId()
                .toString();
    }

    private String findSystemPaymentMethodId(String name) {
        return paymentMethodRepository.findAll().stream()
                .filter(pm -> pm.isSystem() && pm.getName().equals(name))
                .findFirst()
                .orElseThrow()
                .getId()
                .toString();
    }
}
