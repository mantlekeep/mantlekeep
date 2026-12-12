package dev.mantlekeep.portal.bff.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LogTextTest {

    @Test
    void aLineBreakInAPersonsValueCannotStartAForgedLogLine() {
        assertThat(LogText.of("alice\r\n2026-01-01 ERROR forged")).isEqualTo("alice__2026-01-01 ERROR forged");
        assertThat(LogText.of("a\nb\tc")).isEqualTo("a_b_c");
    }

    @Test
    void anOrdinaryValueIsLeftAsItIsAndNothingIsTheWordNull() {
        assertThat(LogText.of("/apps/payments?x=1")).isEqualTo("/apps/payments?x=1");
        assertThat(LogText.of(null)).isEqualTo("null");
    }
}
