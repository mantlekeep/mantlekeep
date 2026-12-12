package dev.mantlekeep.portal.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** The home path is checked with a pattern that has ONE way to match, so a long refused path is refused at once. */
class PortalLookHomePathTest {

    @Test
    void aLongRefusedHomePathIsRefusedAtOnce() {
        String longRefused = "/" + "-".repeat(50_000) + "!";
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> assertThatThrownBy(() -> new PortalLook("Alpha", longRefused, null, 0))
                .isInstanceOf(IllegalArgumentException.class));
    }

    @Test
    void aScreenHomePathStillPasses() {
        assertThat(new PortalLook("Alpha", "/screens/apps/", null, 0).homePath()).isEqualTo("/screens/apps/");
    }
}
