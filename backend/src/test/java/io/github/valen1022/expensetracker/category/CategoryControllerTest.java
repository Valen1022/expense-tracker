package io.github.valen1022.expensetracker.category;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.valen1022.expensetracker.common.ApiException;
import io.github.valen1022.expensetracker.config.SecurityConfig;
import io.github.valen1022.expensetracker.support.TestTokens;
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

/** Web layer only: no database. Checks the token gate, request validation, parameters and the error shape. */
@WebMvcTest(CategoryController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class CategoryControllerTest {

    private static final long USER = 7L;

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtEncoder jwtEncoder;

    @MockitoBean
    CategoryService categoryService;

    private String bearer() {
        return TestTokens.bearer(jwtEncoder, USER);
    }

    @Test
    void everyCategoryEndpointNeedsAToken() throws Exception {
        mvc.perform(get("/api/v1/categories")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/categories").contentType(APPLICATION_JSON).content("{\"name\":\"Pets\",\"type\":\"EXPENSE\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/v1/categories/1").contentType(APPLICATION_JSON).content("{\"archived\":true}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/categories").header("Authorization", TestTokens.expired(jwtEncoder, USER)))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(categoryService);
    }

    @Test
    void listUsesTheUserFromTheTokenAndDefaultsToActiveCategories() throws Exception {
        when(categoryService.list(USER, null, false))
                .thenReturn(List.of(new CategoryResponse(1L, "Food and drink", CategoryType.EXPENSE, false)));

        mvc.perform(get("/api/v1/categories").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("Food and drink"))
                .andExpect(jsonPath("$[0].type").value("EXPENSE"))
                .andExpect(jsonPath("$[0].archived").value(false));
        verify(categoryService).list(USER, null, false);
    }

    @Test
    void listPassesTheTypeAndArchivedFilters() throws Exception {
        when(categoryService.list(USER, CategoryType.INCOME, true)).thenReturn(List.of());

        mvc.perform(get("/api/v1/categories?type=INCOME&includeArchived=true").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        verify(categoryService).list(USER, CategoryType.INCOME, true);
    }

    @Test
    void listWithAnUnknownTypeAnswers400InTheSharedShape() throws Exception {
        mvc.perform(get("/api/v1/categories?type=SAVINGS").header("Authorization", bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("type"));
    }

    @Test
    void createAnswers201WithTheNewCategory() throws Exception {
        when(categoryService.create(eq(USER), any()))
                .thenReturn(new CategoryResponse(11L, "Pets", CategoryType.EXPENSE, false));

        mvc.perform(post("/api/v1/categories")
                        .header("Authorization", bearer())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"  Pets  \",\"type\":\"EXPENSE\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(11))
                .andExpect(jsonPath("$.name").value("Pets"));

        ArgumentCaptor<CreateCategoryRequest> captor = ArgumentCaptor.forClass(CreateCategoryRequest.class);
        verify(categoryService).create(eq(USER), captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().name()).isEqualTo("Pets");
    }

    @Test
    void createRejectsABlankNameAndAMissingType() throws Exception {
        mvc.perform(post("/api/v1/categories")
                        .header("Authorization", bearer())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(2))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'name')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'type')]").exists());
        verifyNoInteractions(categoryService);
    }

    @Test
    void createRejectsANameOver60Characters() throws Exception {
        mvc.perform(post("/api/v1/categories")
                        .header("Authorization", bearer())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"" + "x".repeat(61) + "\",\"type\":\"EXPENSE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("must be at most 60 characters"));
    }

    @Test
    void createAcceptsANameOfExactly60Characters() throws Exception {
        when(categoryService.create(eq(USER), any()))
                .thenReturn(new CategoryResponse(12L, "x".repeat(60), CategoryType.INCOME, false));

        mvc.perform(post("/api/v1/categories")
                        .header("Authorization", bearer())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"" + "x".repeat(60) + "\",\"type\":\"INCOME\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void createWithAnUnknownTypeNamesTheTypeField() throws Exception {
        mvc.perform(post("/api/v1/categories")
                        .header("Authorization", bearer())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Pets\",\"type\":\"SAVINGS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("type"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("has an invalid value"));
        verifyNoInteractions(categoryService);
    }

    @Test
    void aDuplicateFromTheServiceBecomes409() throws Exception {
        when(categoryService.create(eq(USER), any())).thenThrow(ApiException.conflict("This category already exists"));

        mvc.perform(post("/api/v1/categories")
                        .header("Authorization", bearer())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Pets\",\"type\":\"EXPENSE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This category already exists"))
                .andExpect(jsonPath("$.path").value("/api/v1/categories"));
    }

    @Test
    void patchRenamesAndArchives() throws Exception {
        when(categoryService.update(eq(USER), eq(3L), any()))
                .thenReturn(new CategoryResponse(3L, "Groceries", CategoryType.EXPENSE, true));

        mvc.perform(patch("/api/v1/categories/3")
                        .header("Authorization", bearer())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Groceries\",\"archived\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Groceries"))
                .andExpect(jsonPath("$.archived").value(true));
    }

    @Test
    void patchRejectsABlankNameAndANonBooleanArchivedFlag() throws Exception {
        mvc.perform(patch("/api/v1/categories/3")
                        .header("Authorization", bearer())
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        mvc.perform(patch("/api/v1/categories/3")
                        .header("Authorization", bearer())
                        .contentType(APPLICATION_JSON)
                        .content("{\"archived\":\"maybe\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("archived"));
        verifyNoInteractions(categoryService);
    }

    @Test
    void aNonNumericIdAnswers400() throws Exception {
        mvc.perform(patch("/api/v1/categories/abc")
                        .header("Authorization", bearer())
                        .contentType(APPLICATION_JSON)
                        .content("{\"archived\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("id"));
    }

    @Test
    void thereIsNoDelete() throws Exception {
        mvc.perform(delete("/api/v1/categories/3").header("Authorization", bearer()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
        verifyNoInteractions(categoryService);
    }
}
