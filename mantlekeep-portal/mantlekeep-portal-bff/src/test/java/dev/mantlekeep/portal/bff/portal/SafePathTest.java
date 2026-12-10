package dev.mantlekeep.portal.bff.portal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A configured path is checked against a pattern with ONE way to match it, so a long refused path is refused at once.
 * A pattern whose segments could split many ways backtracks on "/" plus a run of '-' and a bad end: seconds for 50,000.
 */
class SafePathTest {

    private static final String LONG_REFUSED = "/" + "-".repeat(50_000) + "!";

    @Test
    void aLongRefusedPathIsRefusedAtOnceEverywhereAPathIsConfigured() {
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
            assertThatThrownBy(() -> new PortalView("x", LONG_REFUSED, List.of())).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new PortalHome(null, LONG_REFUSED)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new PortalComponent("app", "App", List.of(), null, null, LONG_REFUSED, null, null, null))
                    .isInstanceOf(IllegalArgumentException.class);
        });
    }

    @Test
    void thePlainPathsStillPass() {
        for (String path : List.of("/", "/runs", "/runs/", "/a/b.c/d~e_f-g", "/a/b/")) {
            assertThat(new PortalView("x", path, List.of()).path()).isEqualTo(path);
        }
        for (String refused : List.of("//", "/a//b", "/a b", "a", "/a/../b")) {
            assertThatThrownBy(() -> new PortalView("x", refused, List.of())).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
