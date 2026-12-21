package io.github.valen1022.expensetracker.transaction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TransactionSpecificationsTest {

    @Test
    void plainTextIsLeftAlone() {
        assertThat(TransactionSpecifications.escapeLike("lunch with team")).isEqualTo("lunch with team");
    }

    @Test
    void thePercentSignTheUnderscoreAndTheEscapeCharacterMatchAsThemselves() {
        assertThat(TransactionSpecifications.escapeLike("100%")).isEqualTo("100!%");
        assertThat(TransactionSpecifications.escapeLike("a_b")).isEqualTo("a!_b");
        assertThat(TransactionSpecifications.escapeLike("wow!")).isEqualTo("wow!!");
        assertThat(TransactionSpecifications.escapeLike("%_!")).isEqualTo("!%!_!!");
    }

    @Test
    void aBackslashIsNotSpecialSoItIsNotTouched() {
        assertThat(TransactionSpecifications.escapeLike("c:\\temp")).isEqualTo("c:\\temp");
    }
}
