package com.Jayden.personal_finance_tracking_be.finance;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Jayden.personal_finance_tracking_be.category.repository.CategoryRepository;
import com.Jayden.personal_finance_tracking_be.config.ApiKeyProperties;
import com.Jayden.personal_finance_tracking_be.paymentmethod.repository.PaymentMethodRepository;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@Transactional
class FixedExpenseAndWarningThresholdIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ApiKeyProperties apiKeyProperties;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private PaymentMethodRepository paymentMethodRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").header(apiKeyProperties.headerName(), apiKeyProperties.mobileKey()))
                .build();
    }

    @Test
    void userCanConfigureSpendingWarningThresholdByPercentOrAmount() throws Exception {
        String token = registerUser("warning@example.com", "Jayden", "MYR");

        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "spendingWarningMode", "PERCENT",
                                "spendingWarningValue", 80
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spendingWarningMode").value("PERCENT"))
                .andExpect(jsonPath("$.spendingWarningValue").value(80.00));

        // > 100% is rejected
        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "spendingWarningMode", "PERCENT",
                                "spendingWarningValue", 120
                        ))))
                .andExpect(status().isBadRequest());

        // Switch to fixed amount threshold
        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "spendingWarningMode", "AMOUNT",
                                "spendingWarningValue", 2500.00
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spendingWarningMode").value("AMOUNT"))
                .andExpect(jsonPath("$.spendingWarningValue").value(2500.00));

        // Turn off
        mockMvc.perform(patch("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "spendingWarningMode", "NONE"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spendingWarningMode").value("NONE"))
                .andExpect(jsonPath("$.spendingWarningValue").doesNotExist());
    }

    @Test
    void fixedExpensesAutoApplyIdempotentlyAndPreservePastEntriesOnDelete() throws Exception {
        String token = registerUser("fixed@example.com", "Jayden", "MYR");
        String billsId = categoryRepository.findAll().stream()
                .filter(c -> c.isSystem() && c.getName().equals("Bills"))
                .findFirst().orElseThrow().getId().toString();
        String tngId = paymentMethodRepository.findAll().stream()
                .filter(pm -> pm.isSystem() && pm.getName().equals("TNG"))
                .findFirst().orElseThrow().getId().toString();

        // Creating an active fixed expense auto-applies for the current month
        MvcResult createRes = mockMvc.perform(post("/api/v1/fixed-expenses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", billsId,
                                "paymentMethodId", tngId,
                                "title", "House Rent",
                                "amount", 1200.00,
                                "currency", "MYR",
                                "dayOfMonth", 5
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("House Rent"))
                .andExpect(jsonPath("$.amount").value(1200.00))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        String fixedId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .get("id").asString();

        // Current month already has the 1 auto-created DAILY expense
        mockMvc.perform(get("/api/v1/expenses?usageMode=DAILY")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].title").value("House Rent"));

        // Re-applying for current month is idempotent (appliedCount = 0)
        String currentYm = YearMonth.now(ZoneOffset.UTC).toString();
        mockMvc.perform(post("/api/v1/fixed-expenses/apply?yearMonth=" + currentYm)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appliedCount").value(0));

        // Applying for next month creates 1 new DAILY expense
        String nextYm = YearMonth.now(ZoneOffset.UTC).plusMonths(1).toString();
        mockMvc.perform(post("/api/v1/fixed-expenses/apply?yearMonth=" + nextYm)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.appliedCount").value(1))
                .andExpect(jsonPath("$.createdExpenses", hasSize(1)));

        // Deleting the fixed expense template preserves past generated DAILY expenses
        mockMvc.perform(delete("/api/v1/fixed-expenses/" + fixedId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/expenses?usageMode=DAILY")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)));
    }

    private String registerUser(String email, String displayName, String baseCurrency) throws Exception {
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
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return json.get("accessToken").asString();
    }
}
