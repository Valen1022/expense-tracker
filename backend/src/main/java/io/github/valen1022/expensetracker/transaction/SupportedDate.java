package io.github.valen1022.expensetracker.transaction;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A date between 2000-01-01 and 2099-12-31. The dossier sets no range, but an open one lets a year
 * such as 10000 reach the database, which cannot store it, and the caller gets a server error for
 * what is really a typo. A null passes; {@code @NotNull} reports that.
 */
@Documented
@Constraint(validatedBy = SupportedDateValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface SupportedDate {

    String message() default "must be between 2000-01-01 and 2099-12-31";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
