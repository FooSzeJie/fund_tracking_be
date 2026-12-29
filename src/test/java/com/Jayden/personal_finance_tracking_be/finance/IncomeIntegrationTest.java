package com.Jayden.personal_finance_tracking_be.finance;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.Jayden.personal_finance_tracking_be.config.ApiKeyProperties;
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
class IncomeIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ApiKeyProperties apiKeyProperties;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .defaultRequest(get("/").header(apiKeyProperties.headerName(), apiKeyProperties.mobileKey()))
                .build();
    }

    @Test
    void extraIncomesSupportCrudMultiCurrencyUserIsolationAndAddOntoMonthlyReport() throws Exception {
        String userToken = registerUser("freelancer@example.com", "Jayden", "MYR", 0.00);
        String otherToken = registerUser("other@example.com", "Other", "MYR", 2000.00);

        // Create local MYR part-time income
        MvcResult partTimeRes = mockMvc.perform(post("/api/v1/incomes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Weekend Barista Shift",
                                "source", "Part-time",
                                "amount", 350.00,
                                "currency", "MYR",
                                "incomeDate", "2026-12-12",
                                "note", "Saturday + Sunday"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Weekend Barista Shift"))
                .andExpect(jsonPath("$.source").value("Part-time"))
                .andExpect(jsonPath("$.baseAmount").value(350.00))
                .andReturn();

        String incomeId = objectMapper.readTree(partTimeRes.getResponse().getContentAsString())
                .get("id").asString();

        // Create foreign-currency freelance income (SGD 200 at explicit rate 3.30 -> MYR 660)
        mockMvc.perform(post("/api/v1/incomes")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Client Logo Design",
                                "source", "Freelance",
                                "amount", 200.00,
                                "currency", "SGD",
                                "exchangeRate", 3.30,
                                "incomeDate", "2026-12-20"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency").value("SGD"))
                .andExpect(jsonPath("$.baseCurrency").value("MYR"))
                .andExpect(jsonPath("$.baseAmount").value(660.00));

        // Monthly report adds extra incomes on top of 0 base revenue -> RM 1,010.00
        mockMvc.perform(get("/api/v1/reports/monthly-summary?month=2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyRevenue").value(1010.00))
                .andExpect(jsonPath("$.totalSaved").value(1010.00));

        // Update part-time income amount -> MYR 400.00
        mockMvc.perform(patch("/api/v1/incomes/" + incomeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "amount", 400.00
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseAmount").value(400.00));

        // Other user cannot update or delete (404 user isolation)
        mockMvc.perform(delete("/api/v1/incomes/" + incomeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken))
                .andExpect(status().isNotFound());

        // List incomes for December -> 2 items
        mockMvc.perform(get("/api/v1/incomes?from=2026-12-01&to=2026-12-31")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Delete part-time income -> report drops to RM 660.00
        mockMvc.perform(delete("/api/v1/incomes/" + incomeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/reports/monthly-summary?month=2026-12")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyRevenue").value(660.00));
    }

    private String registerUser(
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
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return json.get("accessToken").asString();
    }
}
