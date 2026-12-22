package io.github.valen1022.expensetracker.transaction;

import io.github.valen1022.expensetracker.auth.CurrentUser;
import io.github.valen1022.expensetracker.budget.BudgetService;
import io.github.valen1022.expensetracker.category.CategoryType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
@Tag(name = "Transactions")
public class TransactionController {

    private final TransactionService transactionService;

    private final BudgetService budgetService;

    public TransactionController(TransactionService transactionService, BudgetService budgetService) {
        this.transactionService = transactionService;
        this.budgetService = budgetService;
    }

    @GetMapping
    @Operation(summary = "List the signed-in user's transactions, filtered, newest first by default "
            + "(page starts at 1, size at most 100, totalAmount is the plain sum of every matching row)")
    public TransactionPage list(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "First date to include, yyyy-MM-dd")
                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last date to include, yyyy-MM-dd")
                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "Only this category") @RequestParam(required = false) Long categoryId,
            @Parameter(description = "INCOME or EXPENSE") @RequestParam(required = false) CategoryType type,
            @Parameter(description = "Words to find in the note, ignoring case") @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "transactionDate, amount or createdAt, then ,asc or ,desc. Default transactionDate,desc")
                    @RequestParam(required = false) String sort) {
        TransactionFilter filter = new TransactionFilter(from, to, categoryId, type, q);
        return transactionService.list(CurrentUser.id(jwt), filter, page, size, sort);
    }

    @GetMapping(value = "/export", produces = "text/csv")
    @Operation(summary = "Download one month (yyyy-MM) as CSV: date, type, category, amount, note; newest first")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal Jwt jwt, @RequestParam String month) {
        String csv = transactionService.export(CurrentUser.id(jwt), month);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("transactions-" + month + ".csv").build().toString())
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a transaction; its type is the type of its category")
    public TransactionResponse create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TransactionRequest request) {
        long userId = CurrentUser.id(jwt);
        return withNotice(userId, transactionService.create(userId, request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read one of the signed-in user's transactions")
    public TransactionResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return transactionService.get(CurrentUser.id(jwt), id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace a transaction; it may keep an archived category but cannot move into one")
    public TransactionResponse update(
            @AuthenticationPrincipal Jwt jwt, @PathVariable long id, @Valid @RequestBody TransactionRequest request) {
        long userId = CurrentUser.id(jwt);
        return withNotice(userId, transactionService.update(userId, id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a transaction")
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        transactionService.delete(CurrentUser.id(jwt), id);
    }

    /** Worked out after the save has committed, so the transaction is kept whatever the notice says. */
    private TransactionResponse withNotice(long userId, TransactionResponse saved) {
        if (saved.type() != CategoryType.EXPENSE) {
            return saved;
        }
        return saved.withBudgetNotice(
                budgetService.noticeFor(userId, saved.categoryId(), saved.transactionDate()));
    }
}
