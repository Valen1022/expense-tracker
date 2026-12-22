package io.github.valen1022.expensetracker.budget;

import io.github.valen1022.expensetracker.auth.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/budgets")
@Tag(name = "Budgets")
public class BudgetController {

    private final BudgetService budgetService;

    public BudgetController(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @GetMapping
    @Operation(summary = "The budgets of a month (yyyy-MM) with what was spent against each")
    public List<BudgetResponse> list(@AuthenticationPrincipal Jwt jwt, @RequestParam String month) {
        return budgetService.list(CurrentUser.id(jwt), month);
    }

    @PutMapping("/{month}/{categoryId}")
    @Operation(summary = "Create or replace the budget of an expense category for a month")
    public BudgetResponse save(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String month,
            @PathVariable long categoryId,
            @Valid @RequestBody BudgetRequest request) {
        return budgetService.save(CurrentUser.id(jwt), month, categoryId, request.amount());
    }

    @DeleteMapping("/{month}/{categoryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a budget")
    public void delete(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String month, @PathVariable long categoryId) {
        budgetService.delete(CurrentUser.id(jwt), month, categoryId);
    }
}
