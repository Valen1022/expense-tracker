package io.github.valen1022.expensetracker.summary;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.valen1022.expensetracker.common.ApiException;
import io.github.valen1022.expensetracker.config.SecurityConfig;
import io.github.valen1022.expensetracker.support.TestTokens;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Web layer only: no database. Checks the token gate, the parameter and the shape of the JSON. */
@WebMvcTest(SummaryController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class SummaryControllerTest {

    private static final long USER = 7L;

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtEncoder jwtEncoder;

    @MockitoBean
    SummaryService summaryService;

    private String bearer() {
        return TestTokens.bearer(jwtEncoder, USER);
    }

    @Test
    void needsASignedInUser() throws Exception {
        mvc.perform(get("/api/v1/summary/monthly").param("month", "2026-12")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/summary/monthly").param("month", "2026-12").header("Authorization", TestTokens.expired(jwtEncoder, USER)))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(summaryService);
    }

    @Test
    void asksForTheMonthOfTheSignedInUserAndNotOfAnyoneElse() throws Exception {
        when(summaryService.monthly(eq(USER), eq("2026-12"))).thenReturn(new MonthlySummary(
                new BigDecimal("8500000.00"), new BigDecimal("3120000.00"), new BigDecimal("5380000.00"),
                new BigDecimal("2800000.00"), new BigDecimal("11.43"),
                List.of(new MonthlySummary.CategoryShare(3, "Food", new BigDecimal("3120000.00"), new BigDecimal("100.00"))),
                List.of(new MonthlySummary.DayExpense(LocalDate.of(2026, 12, 1), new BigDecimal("3120000.00")))));

        mvc.perform(get("/api/v1/summary/monthly").param("month", "2026-12").param("userId", "99").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"totalIncome\":8500000.00")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"balance\":5380000.00")))
                .andExpect(jsonPath("$.byCategory[0].categoryId").value(3))
                .andExpect(jsonPath("$.byCategory[0].name").value("Food"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"percent\":100.00")))
                .andExpect(jsonPath("$.daily[0].date").value("2026-12-01"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"expense\":3120000.00")));

        verify(summaryService).monthly(USER, "2026-12");
    }

    @Test
    void aMissingMonthIsA400NamingTheField() throws Exception {
        mvc.perform(get("/api/v1/summary/monthly").header("Authorization", bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("month"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("is required"));
    }

    @Test
    void aRefusalFromTheServiceReachesTheCallerAsA400() throws Exception {
        when(summaryService.monthly(eq(USER), eq("2026-13"))).thenThrow(ApiException.invalidField("month", "must be written yyyy-MM, for example 2026-12"));

        mvc.perform(get("/api/v1/summary/monthly").param("month", "2026-13").header("Authorization", bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/api/v1/summary/monthly"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("month"));
    }

    @Test
    void onlyGetIsAllowed() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/summary/monthly").param("month", "2026-12").header("Authorization", bearer()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isMethodNotAllowed());
    }
}
