package io.github.valen1022.expensetracker.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.valen1022.expensetracker.budget.BudgetService;
import io.github.valen1022.expensetracker.category.CategoryType;
import io.github.valen1022.expensetracker.common.ApiException;
import io.github.valen1022.expensetracker.config.SecurityConfig;
import io.github.valen1022.expensetracker.support.TestTokens;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Web layer only: no database. Checks the token gate, request validation, parameters and the error shape. */
@WebMvcTest(TransactionController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class TransactionControllerTest {

    private static final long USER = 7L;

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtEncoder jwtEncoder;

    @MockitoBean
    TransactionService transactionService;

    @MockitoBean
    BudgetService budgetService;

    private String bearer() {
        return TestTokens.bearer(jwtEncoder, USER);
    }

    private ResultActions postTransaction(String json) throws Exception {
        return mvc.perform(post("/api/v1/transactions")
                .header("Authorization", bearer())
                .contentType(APPLICATION_JSON)
                .content(json));
    }

    private static String body(String amount) {
        return "{\"categoryId\":3,\"amount\":%s,\"transactionDate\":\"2026-12-17\",\"note\":\"Lunch\"}".formatted(amount);
    }

    private static TransactionResponse sample() {
        return new TransactionResponse(
                412L, 3L, "Food and drink", CategoryType.EXPENSE, new BigDecimal("45000.00"),
                LocalDate.parse("2026-12-17"), "Lunch with team", Instant.parse("2026-12-17T04:12:09.123Z"));
    }

    @Test
    void everyTransactionEndpointNeedsAToken() throws Exception {
        mvc.perform(get("/api/v1/transactions")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/transactions").contentType(APPLICATION_JSON).content(body("10")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/transactions").header("Authorization", TestTokens.expired(jwtEncoder, USER)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(transactionService);
    }

    @Test
    void aValidPostAnswers201WithTheShapeFromTheDossier() throws Exception {
        when(transactionService.create(eq(USER), any(TransactionRequest.class))).thenReturn(sample());

        postTransaction("{\"categoryId\":3,\"amount\":45000.00,\"transactionDate\":\"2026-12-17\",\"note\":\"Lunch with team\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(412))
                .andExpect(jsonPath("$.categoryId").value(3))
                .andExpect(jsonPath("$.categoryName").value("Food and drink"))
                .andExpect(jsonPath("$.type").value("EXPENSE"))
                .andExpect(jsonPath("$.amount").value(45000.00))
                .andExpect(jsonPath("$.transactionDate").value("2026-12-17"))
                .andExpect(jsonPath("$.note").value("Lunch with team"))
                .andExpect(jsonPath("$.createdAt").value("2026-12-17T04:12:09.123Z"));

        ArgumentCaptor<TransactionRequest> sent = ArgumentCaptor.forClass(TransactionRequest.class);
        verify(transactionService).create(eq(USER), sent.capture());
        assertThat(sent.getValue().categoryId()).isEqualTo(3L);
        assertThat(sent.getValue().amount()).isEqualByComparingTo("45000.00");
        assertThat(sent.getValue().transactionDate()).isEqualTo(LocalDate.parse("2026-12-17"));
    }

    @Test
    void anAmountOfZeroIsRejectedWithTheMessageFromTheDossier() throws Exception {
        postTransaction(body("0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/api/v1/transactions"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("must be greater than 0"));
        verifyNoInteractions(transactionService);
    }

    @Test
    void negativeAmountsTooManyDecimalsAndTooBigAmountsAreRejected() throws Exception {
        postTransaction(body("-5")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("must be greater than 0"));
        postTransaction(body("10.123")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].message").value("must have at most 2 decimal places"));
        postTransaction(body("1000000000000.00")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].message").value("must be at most 999999999999.99"));
        postTransaction(body("1E+20")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"));
        verifyNoInteractions(transactionService);
    }

    @Test
    void datesOutsideTheSupportedYearsAreRejectedNotServerErrors() throws Exception {
        for (String date : new String[] {"1999-12-31", "2100-01-01", "+10000-01-01", "-0001-01-01", "0001-01-01"}) {
            postTransaction("{\"categoryId\":3,\"amount\":10,\"transactionDate\":\"%s\"}".formatted(date))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("transactionDate"))
                    .andExpect(jsonPath("$.fieldErrors[0].message").value("must be between 2000-01-01 and 2099-12-31"));
        }
        verifyNoInteractions(transactionService);
    }

    @Test
    void theFirstAndLastSupportedDatesPass() throws Exception {
        when(transactionService.create(eq(USER), any(TransactionRequest.class))).thenReturn(sample());

        for (String date : new String[] {"2000-01-01", "2099-12-31"}) {
            postTransaction("{\"categoryId\":3,\"amount\":10,\"transactionDate\":\"%s\"}".formatted(date))
                    .andExpect(status().isCreated());
        }
    }

    @Test
    void theLargestAllowedAmountPasses() throws Exception {
        when(transactionService.create(eq(USER), any(TransactionRequest.class))).thenReturn(sample());

        postTransaction(body("999999999999.99")).andExpect(status().isCreated());
    }

    @Test
    void trailingZerosDoNotCountAsDecimals() throws Exception {
        when(transactionService.create(eq(USER), any(TransactionRequest.class))).thenReturn(sample());

        postTransaction(body("10.100")).andExpect(status().isCreated());

        ArgumentCaptor<TransactionRequest> sent = ArgumentCaptor.forClass(TransactionRequest.class);
        verify(transactionService).create(eq(USER), sent.capture());
        assertThat(sent.getValue().amount()).isEqualByComparingTo("10.10");
    }

    @Test
    void missingFieldsEachGetOneFieldError() throws Exception {
        postTransaction("{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(3))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='amount')].message").value("must not be null"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='categoryId')].message").value("must not be null"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field=='transactionDate')].message").value("must not be null"));
        verifyNoInteractions(transactionService);
    }

    @Test
    void aNoteOver255CharactersIsRejectedAndABlankNoteBecomesNone() throws Exception {
        postTransaction("{\"categoryId\":3,\"amount\":10,\"transactionDate\":\"2026-12-17\",\"note\":\"%s\"}".formatted("x".repeat(256)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("note"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("must be at most 255 characters"));

        when(transactionService.create(eq(USER), any(TransactionRequest.class))).thenReturn(sample());
        postTransaction("{\"categoryId\":3,\"amount\":10,\"transactionDate\":\"2026-12-17\",\"note\":\"   \"}")
                .andExpect(status().isCreated());
        ArgumentCaptor<TransactionRequest> sent = ArgumentCaptor.forClass(TransactionRequest.class);
        verify(transactionService).create(eq(USER), sent.capture());
        assertThat(sent.getValue().note()).isNull();
    }

    @Test
    void valuesOfTheWrongTypeAreFieldErrorsNotServerErrors() throws Exception {
        postTransaction("{\"categoryId\":3,\"amount\":\"abc\",\"transactionDate\":\"2026-12-17\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("has an invalid value"));
        postTransaction("{\"categoryId\":3,\"amount\":10,\"transactionDate\":\"17/12/2026\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("transactionDate"));
        postTransaction("{\"categoryId\":\"three\",\"amount\":10,\"transactionDate\":\"2026-12-17\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("categoryId"));
        postTransaction("not json").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request body is missing or malformed"));
        verifyNoInteractions(transactionService);
    }

    @Test
    void anErrorFromTheServiceKeepsItsStatusAndFieldErrors() throws Exception {
        when(transactionService.create(eq(USER), any(TransactionRequest.class)))
                .thenThrow(ApiException.invalidField("categoryId", "is archived; choose an active category"));

        postTransaction(body("10")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("categoryId"));

        when(transactionService.create(eq(USER), any(TransactionRequest.class)))
                .thenThrow(ApiException.notFound("Category not found"));

        postTransaction(body("10")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Category not found"));
    }

    @Test
    void listUsesTheUserFromTheTokenAndDefaultsToPageOneOfTwentyWithNoFilter() throws Exception {
        when(transactionService.list(USER, TransactionFilter.none(), 1, 20, null))
                .thenReturn(new TransactionPage(List.of(sample()), 1, 20, 1, 1, new BigDecimal("45000.00")));

        mvc.perform(get("/api/v1/transactions").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].categoryName").value("Food and drink"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.totalAmount").value(45000.00));
        verify(transactionService).list(USER, TransactionFilter.none(), 1, 20, null);
    }

    @Test
    void listPassesPageAndSizeAndRejectsNonNumbers() throws Exception {
        when(transactionService.list(USER, TransactionFilter.none(), 3, 50, null))
                .thenReturn(new TransactionPage(List.of(), 3, 50, 0, 0, BigDecimal.ZERO));

        mvc.perform(get("/api/v1/transactions?page=3&size=50").header("Authorization", bearer()))
                .andExpect(status().isOk());
        verify(transactionService).list(USER, TransactionFilter.none(), 3, 50, null);

        mvc.perform(get("/api/v1/transactions?page=two").header("Authorization", bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("page"));
    }

    @Test
    void listPassesEveryFilterAndTheSortToTheService() throws Exception {
        TransactionFilter filter = new TransactionFilter(
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"), 3L, CategoryType.EXPENSE, "lunch");
        when(transactionService.list(USER, filter, 2, 10, "amount,desc"))
                .thenReturn(new TransactionPage(List.of(), 2, 10, 0, 0, BigDecimal.ZERO));

        mvc.perform(get("/api/v1/transactions")
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-31")
                        .param("categoryId", "3")
                        .param("type", "EXPENSE")
                        .param("q", "lunch")
                        .param("page", "2")
                        .param("size", "10")
                        .param("sort", "amount,desc")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk());

        verify(transactionService).list(USER, filter, 2, 10, "amount,desc");
    }

    @Test
    void emptyFilterValuesFromAnEmptyFormCountAsNoFilter() throws Exception {
        TransactionFilter none = new TransactionFilter(null, null, null, null, "");
        when(transactionService.list(USER, none, 1, 20, ""))
                .thenReturn(new TransactionPage(List.of(), 1, 20, 0, 0, BigDecimal.ZERO));

        mvc.perform(get("/api/v1/transactions?from=&to=&categoryId=&type=&q=&sort=").header("Authorization", bearer()))
                .andExpect(status().isOk());

        verify(transactionService).list(USER, none, 1, 20, "");
    }

    @Test
    void aFilterValueOfTheWrongShapeIsA400OnThatFieldAndTheServiceIsNeverCalled() throws Exception {
        for (String[] bad : new String[][] {
            {"from", "17-12-2026"}, {"from", "2026-02-30"}, {"to", "tomorrow"}, {"categoryId", "abc"},
            {"type", "SAVINGS"}, {"type", "expense"}
        }) {
            mvc.perform(get("/api/v1/transactions").param(bad[0], bad[1]).header("Authorization", bearer()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Validation failed"))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value(bad[0]));
        }

        verifyNoInteractions(transactionService);
    }

    @Test
    void theServiceRejectionsOfAFilterReachTheCallerAsA400WithTheFieldError() throws Exception {
        when(transactionService.list(eq(USER), any(TransactionFilter.class), eq(1), eq(20), eq("note")))
                .thenThrow(ApiException.invalidField("sort", TransactionSort.HELP));

        mvc.perform(get("/api/v1/transactions?sort=note").header("Authorization", bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("sort"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(TransactionSort.HELP));
    }

    // ------------------------------------------------------------------------------ get, put, delete

    private ResultActions putTransaction(String id, String json) throws Exception {
        return mvc.perform(put("/api/v1/transactions/" + id)
                .header("Authorization", bearer())
                .contentType(APPLICATION_JSON)
                .content(json));
    }

    @Test
    void theEndpointsForOneTransactionNeedATokenToo() throws Exception {
        mvc.perform(get("/api/v1/transactions/412")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/transactions/412").contentType(APPLICATION_JSON).content(body("10")))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/transactions/412")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/v1/transactions/412").header("Authorization", TestTokens.expired(jwtEncoder, USER)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(transactionService);
    }

    @Test
    void getReadsOneTransactionOfTheCaller() throws Exception {
        when(transactionService.get(USER, 412L)).thenReturn(sample());

        mvc.perform(get("/api/v1/transactions/412").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(412))
                .andExpect(jsonPath("$.categoryName").value("Food and drink"))
                .andExpect(jsonPath("$.type").value("EXPENSE"));
    }

    @Test
    void aMissingTransactionKeepsItsStatusAndTheErrorShape() throws Exception {
        when(transactionService.get(USER, 9L)).thenThrow(ApiException.notFound("Transaction not found"));

        mvc.perform(get("/api/v1/transactions/9").header("Authorization", bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Transaction not found"))
                .andExpect(jsonPath("$.path").value("/api/v1/transactions/9"));
    }

    @Test
    void anIdThatIsNotANumberIsABadRequestOnTheIdField() throws Exception {
        for (String id : new String[] {"abc", "1.5", "99999999999999999999"}) {
            mvc.perform(get("/api/v1/transactions/" + id).header("Authorization", bearer()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("id"));
        }
        verifyNoInteractions(transactionService);
    }

    @Test
    void putUsesTheUserFromTheTokenTheIdFromThePathAndTheBody() throws Exception {
        when(transactionService.update(eq(USER), eq(412L), any(TransactionRequest.class))).thenReturn(sample());

        putTransaction("412", body("45000.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(412));

        ArgumentCaptor<TransactionRequest> sent = ArgumentCaptor.forClass(TransactionRequest.class);
        verify(transactionService).update(eq(USER), eq(412L), sent.capture());
        assertThat(sent.getValue().categoryId()).isEqualTo(3L);
        assertThat(sent.getValue().amount()).isEqualByComparingTo("45000");
        assertThat(sent.getValue().note()).isEqualTo("Lunch");
    }

    @Test
    void putChecksTheBodyLikePostDoesAndNeverReachesTheService() throws Exception {
        putTransaction("412", body("0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("amount"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("must be greater than 0"));
        putTransaction("412", "{\"categoryId\":3,\"amount\":10,\"transactionDate\":\"2100-01-01\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("transactionDate"));
        putTransaction("412", "{}").andExpect(status().isBadRequest());
        verifyNoInteractions(transactionService);
    }

    @Test
    void deleteAnswers204WithNoBody() throws Exception {
        mvc.perform(delete("/api/v1/transactions/412").header("Authorization", bearer()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(transactionService).delete(USER, 412L);
    }

    @Test
    void deleteOfAMissingTransactionIs404() throws Exception {
        org.mockito.Mockito.doThrow(ApiException.notFound("Transaction not found")).when(transactionService).delete(USER, 9L);

        mvc.perform(delete("/api/v1/transactions/9").header("Authorization", bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Transaction not found"));
    }
}
