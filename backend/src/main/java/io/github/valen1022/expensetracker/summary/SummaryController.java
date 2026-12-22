package io.github.valen1022.expensetracker.summary;

import io.github.valen1022.expensetracker.auth.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/summary")
@Tag(name = "Summary")
public class SummaryController {

    private final SummaryService summaryService;

    public SummaryController(SummaryService summaryService) {
        this.summaryService = summaryService;
    }

    @GetMapping("/monthly")
    @Operation(summary = "Income, expense and balance of one month, the expenses per category with their percentage, "
            + "the expense of every day of the month and the change against the month before")
    public MonthlySummary monthly(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "The month, yyyy-MM, from 2000-01 to 2099-12", example = "2026-12")
                    @RequestParam String month) {
        return summaryService.monthly(CurrentUser.id(jwt), month);
    }
}
