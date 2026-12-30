package com.Jayden.personal_finance_tracking_be.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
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
import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.config.ApiKeyProperties;
import com.Jayden.personal_finance_tracking_be.expense.repository.ExpenseRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.FinanceGroupRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupExpenseSplitRepository;
import com.Jayden.personal_finance_tracking_be.group.repository.GroupMemberRepository;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import com.Jayden.personal_finance_tracking_be.revenue.repository.MonthlyRevenueRepository;
import com.Jayden.personal_finance_tracking_be.user.repository.UserRepository;
import java.util.List;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class TravelGroupAndExchangeIntegrationTest {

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
    void cleanDatabase() {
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
        userRepository.deleteAll();
    }

    @Test
    void exchange_ratesAndConversionsIncludingCrossRates() throws Exception {
        JsonNode auth = registerUser("fx@example.com", "Jayden", "MYR");
        String token = auth.get("accessToken").asString();

        mockMvc.perform(get("/api/v1/exchange/rates?base=MYR")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.base").value("MYR"))
                .andExpect(jsonPath("$.rates.MYR").value(1.0))
                .andExpect(jsonPath("$.rates.SGD", notNullValue()))
                .andExpect(jsonPath("$.rates.USD", notNullValue()))
                .andExpect(jsonPath("$.updatedAt", notNullValue()));

        // Direct conversion SGD -> MYR (50 * 3.30 = 165.00)
        mockMvc.perform(get("/api/v1/exchange/convert?from=SGD&to=MYR&amount=50")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("SGD"))
                .andExpect(jsonPath("$.to").value("MYR"))
                .andExpect(jsonPath("$.amount").value(50.00))
                .andExpect(jsonPath("$.rate").value(3.3))
                .andExpect(jsonPath("$.convertedAmount").value(165.00));

        // Cross-rate triangulation SGD -> USD via MYR pivot
        mockMvc.perform(get("/api/v1/exchange/convert?from=SGD&to=USD&amount=100")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.convertedAmount").value(74.16));

        // Unknown currency returns 404; negative amount returns 400
        mockMvc.perform(get("/api/v1/exchange/convert?from=ZZZ&to=MYR&amount=10")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/exchange/convert?from=SGD&to=MYR&amount=-5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sharedGroup_inviteCodeAccessControlDualCurrencySummaryAndSettlements() throws Exception {
        JsonNode owner = registerUser("owner@example.com", "Jayden", "MYR");
        JsonNode member = registerUser("member@example.com", "Darren", "MYR");
        JsonNode outsider = registerUser("outsider@example.com", "Outsider", "MYR");

        String ownerToken = owner.get("accessToken").asString();
        String memberToken = member.get("accessToken").asString();
        String outsiderToken = outsider.get("accessToken").asString();
        String ownerId = owner.get("user").get("id").asString();
        String memberId = member.get("user").get("id").asString();

        String fnbId = findSystemCategoryId("Food & Beverage");
        String transportId = findSystemCategoryId("Transport");
        String cardId = findSystemPaymentMethodId("Credit Card");
        String cashId = findSystemPaymentMethodId("Cash");

        // Owner creates a SHARED group in SGD with starting budget 1000.00
        MvcResult createRes = mockMvc.perform(post("/api/v1/groups")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Singapore Trip 2026",
                                "description", "Long weekend food & sightseeing",
                                "mode", "SHARED",
                                "currency", "sgd",
                                "budgetAmount", 1000.00,
                                "startDate", "2026-12-24",
                                "endDate", "2026-12-27"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mode").value("SHARED"))
                .andExpect(jsonPath("$.currency").value("SGD"))
                .andExpect(jsonPath("$.inviteCode", matchesPattern("^\\d{6}$")))
                .andExpect(jsonPath("$.remainingAmount").value(1000.00))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andReturn();

        JsonNode groupJson = objectMapper.readTree(createRes.getResponse().getContentAsString());
        String groupId = groupJson.get("id").asString();
        String inviteCode = groupJson.get("inviteCode").asString();

        // Member joins by invitation number
        mockMvc.perform(post("/api/v1/groups/join")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("inviteCode", inviteCode))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(groupId))
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.memberCount").value(2));

        // Duplicate join returns 409
        mockMvc.perform(post("/api/v1/groups/join")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("inviteCode", inviteCode))))
                .andExpect(status().isConflict());

        // Outsider cannot view group, summary, members, or expenses (403)
        mockMvc.perform(get("/api/v1/groups/" + groupId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/groups/" + groupId + "/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/expenses?groupId=" + groupId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // Regular member cannot perform owner-only actions (403)
        mockMvc.perform(patch("/api/v1/groups/" + groupId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Hijacked"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/groups/" + groupId + "/regenerate-invite-code")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isForbidden());

        // Owner regenerates invite code; old code stops working
        MvcResult regenRes = mockMvc.perform(post("/api/v1/groups/" + groupId + "/regenerate-invite-code")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inviteCode", not(inviteCode)))
                .andReturn();
        String newInviteCode = objectMapper.readTree(regenRes.getResponse().getContentAsString())
                .get("inviteCode").asString();
        assertThat(newInviteCode).matches("^\\d{6}$");

        mockMvc.perform(post("/api/v1/groups/join")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("inviteCode", inviteCode))))
                .andExpect(status().isNotFound());

        // Owner records SGD 25.00 expense (explicit rate 3.30 -> MYR 82.50, equal split default)
        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "GROUP",
                                "groupId", groupId,
                                "categoryId", fnbId,
                                "paymentMethodId", cardId,
                                "amount", 25.00,
                                "currency", "SGD",
                                "exchangeRate", 3.30,
                                "expenseDate", "2026-12-24",
                                "note", "Dinner at Marina Bay"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.baseCurrency").value("MYR"))
                .andExpect(jsonPath("$.baseAmount").value(82.50))
                .andExpect(jsonPath("$.groupCurrency").value("SGD"))
                .andExpect(jsonPath("$.groupAmount").value(25.00));

        // Member records SGD 75.00 expense with explicit custom splits (auto-resolves 3.30 -> MYR 247.50)
        MvcResult splitExpenseRes = mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "GROUP",
                                "groupId", groupId,
                                "categoryId", transportId,
                                "paymentMethodId", cashId,
                                "amount", 75.00,
                                "currency", "SGD",
                                "expenseDate", "2026-12-25",
                                "note", "Airport taxi & train passes",
                                "splits", List.of(
                                        Map.of("userId", ownerId, "shareAmount", 50.00),
                                        Map.of("userId", memberId, "shareAmount", 25.00)
                                )
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.baseAmount").value(247.50))
                .andExpect(jsonPath("$.groupAmount").value(75.00))
                .andExpect(jsonPath("$.splits", hasSize(2)))
                .andReturn();

        JsonNode splitExpenseJson = objectMapper.readTree(splitExpenseRes.getResponse().getContentAsString());
        String ownerSplitId = null;
        for (JsonNode splitNode : splitExpenseJson.get("splits")) {
            if (splitNode.get("userId").asString().equals(ownerId)) {
                ownerSplitId = splitNode.get("id").asString();
            }
        }
        assertThat(ownerSplitId).isNotNull();

        // Live Group Summary in both SGD (group) and MYR (home)
        mockMvc.perform(get("/api/v1/groups/" + groupId + "/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("SGD"))
                .andExpect(jsonPath("$.budgetAmount").value(1000.00))
                .andExpect(jsonPath("$.totalSpent").value(100.00))
                .andExpect(jsonPath("$.remainingAmount").value(900.00))
                .andExpect(jsonPath("$.percentUsed").value(10.00))
                .andExpect(jsonPath("$.isOverBudget").value(false))
                .andExpect(jsonPath("$.homeCurrency").value("MYR"))
                .andExpect(jsonPath("$.budgetAmountHomeCurrency").value(3300.00))
                .andExpect(jsonPath("$.totalSpentHomeCurrency").value(330.00))
                .andExpect(jsonPath("$.remainingAmountHomeCurrency").value(2970.00))
                .andExpect(jsonPath("$.spendingByCategory", hasSize(2)))
                .andExpect(jsonPath("$.spendingByCategory[0].categoryName").value("Transport"))
                .andExpect(jsonPath("$.spendingByCategory[0].totalAmount").value(75.00))
                .andExpect(jsonPath("$.spendingByCategory[1].categoryName").value("Food & Beverage"))
                .andExpect(jsonPath("$.spendingByCategory[1].totalAmount").value(25.00));

        // Settlements:
        // Expense 1 (25.00 paid by owner, default equal split -> 12.50 each)
        // Expense 2 (75.00 paid by member, explicit split -> owner 50.00, member 25.00)
        // Totals: owner paid 25.00, share 62.50 -> net -37.50; member paid 75.00, share 37.50 -> net +37.50
        // Transfer: owner -> member 37.50
        mockMvc.perform(get("/api/v1/groups/" + groupId + "/settlements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("SGD"))
                .andExpect(jsonPath("$.totalGroupSpending").value(100.00))
                .andExpect(jsonPath("$.transfers", hasSize(1)))
                .andExpect(jsonPath("$.transfers[0].fromUserId").value(ownerId))
                .andExpect(jsonPath("$.transfers[0].toUserId").value(memberId))
                .andExpect(jsonPath("$.transfers[0].amount").value(37.50));

        // Mark owner's 50.00 split on Expense 2 as settled -> now member owes owner 12.50 from Expense 1
        mockMvc.perform(patch("/api/v1/groups/" + groupId + "/splits/" + ownerSplitId + "/settle")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("settled", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSettled").value(true))
                .andExpect(jsonPath("$.settledAt", notNullValue()));

        mockMvc.perform(get("/api/v1/groups/" + groupId + "/settlements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transfers", hasSize(1)))
                .andExpect(jsonPath("$.transfers[0].fromUserId").value(memberId))
                .andExpect(jsonPath("$.transfers[0].toUserId").value(ownerId))
                .andExpect(jsonPath("$.transfers[0].amount").value(12.50));

        // List members (2), owner cannot leave (400), member leaves cleanly (204)
        mockMvc.perform(get("/api/v1/groups/" + groupId + "/members")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(delete("/api/v1/groups/" + groupId + "/members/" + ownerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/v1/groups/" + groupId + "/members/" + memberId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isNoContent());

        // Archive and delete group
        mockMvc.perform(delete("/api/v1/groups/" + groupId + "?archive=true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/groups")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/v1/groups?includeArchived=true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].isArchived").value(true));
    }

    @Test
    void group_zeroOrOmittedBudgetTracksOpenSpendingWithoutOverBudgetFlag() throws Exception {
        JsonNode owner = registerUser("nobudget@example.com", "Jayden", "MYR");
        String token = owner.get("accessToken").asString();
        String fnbId = findSystemCategoryId("Food & Beverage");
        String cashId = findSystemPaymentMethodId("Cash");

        // Create group with omitted budgetAmount (defaults to 0)
        MvcResult createRes = mockMvc.perform(post("/api/v1/groups")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Open Singapore Trip",
                                "mode", "PERSONAL",
                                "currency", "SGD"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.budgetAmount").value(0.00))
                .andExpect(jsonPath("$.totalSpent").value(0.00))
                .andReturn();

        String groupId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .get("id").asString();

        // Log a group expense under this no-budget group
        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "GROUP",
                                "groupId", groupId,
                                "categoryId", fnbId,
                                "paymentMethodId", cashId,
                                "amount", 120.00,
                                "currency", "SGD",
                                "exchangeRate", 3.30,
                                "expenseDate", "2026-12-28",
                                "title", "Chilli crab"
                        ))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/groups/" + groupId + "/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.budgetAmount").value(0.00))
                .andExpect(jsonPath("$.totalSpent").value(120.00))
                .andExpect(jsonPath("$.isOverBudget").value(false))
                .andExpect(jsonPath("$.percentUsed").value(0.00));
    }

    @Test
    void groupSupportsCustomHomeCurrencyOnCreateAndUpdate() throws Exception {
        JsonNode owner = registerUser("customhome@example.com", "Jayden", "MYR");
        String token = owner.get("accessToken").asString();

        // Create SGD group with custom USD homeCurrency (overriding MYR profile currency)
        MvcResult createRes = mockMvc.perform(post("/api/v1/groups")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "US-Compare Singapore Trip",
                                "mode", "PERSONAL",
                                "currency", "SGD",
                                "homeCurrency", "usd",
                                "budgetAmount", 500.00
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency").value("SGD"))
                .andExpect(jsonPath("$.homeCurrency").value("USD"))
                .andReturn();

        String groupId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .get("id").asString();

        mockMvc.perform(get("/api/v1/groups/" + groupId + "/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeCurrency").value("USD"));

        // Update homeCurrency to MYR
        mockMvc.perform(patch("/api/v1/groups/" + groupId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "homeCurrency", "MYR"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeCurrency").value("MYR"));

        mockMvc.perform(get("/api/v1/groups/" + groupId + "/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeCurrency").value("MYR"));
    }

    @Test
    void sharedGroup_selfPayAndSelectedMemberSplitsComputeAccurateSettlementsAndSummary() throws Exception {
        JsonNode alice = registerUser("alice@example.com", "Alice", "MYR");
        JsonNode bob = registerUser("bob@example.com", "Bob", "MYR");
        JsonNode charlie = registerUser("charlie@example.com", "Charlie", "MYR");

        String aliceToken = alice.get("accessToken").asString();
        String bobToken = bob.get("accessToken").asString();
        String charlieToken = charlie.get("accessToken").asString();
        String aliceId = alice.get("user").get("id").asString();
        String bobId = bob.get("user").get("id").asString();
        String charlieId = charlie.get("user").get("id").asString();

        String fnbId = findSystemCategoryId("Food & Beverage");
        String itemId = findSystemCategoryId("Item");
        String cardId = findSystemPaymentMethodId("Credit Card");

        MvcResult createRes = mockMvc.perform(post("/api/v1/groups")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Penang Roadtrip",
                                "mode", "SHARED",
                                "currency", "MYR",
                                "budgetAmount", 1000.00
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode grp = objectMapper.readTree(createRes.getResponse().getContentAsString());
        String groupId = grp.get("id").asString();
        String inviteCode = grp.get("inviteCode").asString();

        mockMvc.perform(post("/api/v1/groups/join")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("inviteCode", inviteCode))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/groups/join")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + charlieToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("inviteCode", inviteCode))))
                .andExpect(status().isOk());

        // 1. SELF pay cannot be combined with explicit splits (400)
        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "GROUP",
                                "groupId", groupId,
                                "categoryId", itemId,
                                "paymentMethodId", cardId,
                                "amount", 50.00,
                                "currency", "MYR",
                                "expenseDate", "2026-12-30",
                                "title", "Invalid self split",
                                "splitMode", "SELF",
                                "splits", List.of(Map.of("userId", aliceId, "shareAmount", 50.00))
                        ))))
                .andExpect(status().isBadRequest());

        // 2. Alice records MYR 60.00 SELF pay souvenir (counts in totalSpent, $0 owed by Bob/Charlie)
        mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "GROUP",
                                "groupId", groupId,
                                "categoryId", itemId,
                                "paymentMethodId", cardId,
                                "amount", 60.00,
                                "currency", "MYR",
                                "expenseDate", "2026-12-30",
                                "title", "Personal souvenir",
                                "splitMode", "SELF"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.splitMode").value("SELF"))
                .andExpect(jsonPath("$.splits", hasSize(0)));

        // 3. Alice records MYR 100.00 SHARED dinner split between Alice & Bob only (Charlie excluded -> 50 each)
        MvcResult sharedExpRes = mockMvc.perform(post("/api/v1/expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "GROUP",
                                "groupId", groupId,
                                "categoryId", fnbId,
                                "paymentMethodId", cardId,
                                "amount", 100.00,
                                "currency", "MYR",
                                "expenseDate", "2026-12-30",
                                "title", "Seafood dinner",
                                "splitMode", "SHARED",
                                "splits", List.of(
                                        Map.of("userId", aliceId, "shareAmount", 50.00),
                                        Map.of("userId", bobId, "shareAmount", 50.00)
                                )
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.splitMode").value("SHARED"))
                .andExpect(jsonPath("$.splits", hasSize(2)))
                .andReturn();
        String sharedExpenseId = objectMapper.readTree(sharedExpRes.getResponse().getContentAsString())
                .get("id").asString();

        // Summary: totalSpent = 160.00 (sharedSpent = 100.00, selfPaySpent = 60.00)
        mockMvc.perform(get("/api/v1/groups/" + groupId + "/summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bobToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSpent").value(160.00))
                .andExpect(jsonPath("$.sharedSpent").value(100.00))
                .andExpect(jsonPath("$.selfPaySpent").value(60.00));

        // Settlements:
        // Alice paid 160, share = 60 (self) + 50 (shared) = 110 -> net +50
        // Bob paid 0, share = 50 -> net -50
        // Charlie paid 0, share = 0 -> net 0
        // Only transfer: Bob -> Alice 50.00
        mockMvc.perform(get("/api/v1/groups/" + groupId + "/settlements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalGroupSpending").value(160.00))
                .andExpect(jsonPath("$.sharedSpending").value(100.00))
                .andExpect(jsonPath("$.selfPaySpending").value(60.00))
                .andExpect(jsonPath("$.transfers", hasSize(1)))
                .andExpect(jsonPath("$.transfers[0].fromUserId").value(bobId))
                .andExpect(jsonPath("$.transfers[0].toUserId").value(aliceId))
                .andExpect(jsonPath("$.transfers[0].amount").value(50.00));

        // Bootstrap includes splitMode and splits for group expenses
        mockMvc.perform(get("/api/v1/bootstrap")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groupExpenses", hasSize(2)))
                .andExpect(jsonPath("$.groupSettlements['" + groupId + "'].sharedSpending").value(100.00))
                .andExpect(jsonPath("$.groupSettlements['" + groupId + "'].selfPaySpending").value(60.00));

        // 4. Switching the MYR 100 dinner to SELF clears splits and removes Bob's debt completely
        mockMvc.perform(put("/api/v1/expenses/" + sharedExpenseId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "usageMode", "GROUP",
                                "groupId", groupId,
                                "categoryId", fnbId,
                                "paymentMethodId", cardId,
                                "amount", 100.00,
                                "currency", "MYR",
                                "expenseDate", "2026-12-30",
                                "title", "Seafood dinner",
                                "splitMode", "SELF"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.splitMode").value("SELF"))
                .andExpect(jsonPath("$.splits", hasSize(0)));

        mockMvc.perform(get("/api/v1/groups/" + groupId + "/settlements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sharedSpending").value(0.00))
                .andExpect(jsonPath("$.selfPaySpending").value(160.00))
                .andExpect(jsonPath("$.transfers", hasSize(0)));

        assertThat(charlieId).isNotBlank();
    }

    private JsonNode registerUser(String email, String displayName, String baseCurrency) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "password123",
                                "displayName", displayName,
                                "baseCurrency", baseCurrency
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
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
