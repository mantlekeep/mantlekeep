package dev.mantlekeep.portal.bff.shell;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** The BFF publishes its API's contract number on {@code me}, so a UI built for a newer one can say so in words. */
class ApiContractTest {

    @Test
    void theNumberIsOnWhatMeAnswers() {
        String me = JsonMapper.builder().build()
                .writeValueAsString(new SignedInUser("kate", "Kate", List.of("Users"), Instant.parse("2026-12-08T00:00:00Z")));
        assertThat(me).contains("\"contract\":" + ApiContract.NUMBER).doesNotContain("token");
    }

    @Test
    void theNumberIsAPositiveInteger() {
        assertThat(ApiContract.NUMBER).isPositive();
    }
}
