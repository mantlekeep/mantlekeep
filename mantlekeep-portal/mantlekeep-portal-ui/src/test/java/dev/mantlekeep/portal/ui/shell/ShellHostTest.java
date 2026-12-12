package dev.mantlekeep.portal.ui.shell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.mantlekeep.portal.ui.PortalLook;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ResponseEntity;

/**
 * The host's two written shell files, bound from settings: a survey-shaped portal with its
 * environment's banner, Alpha task-shaped and cross-environment; brand.css is the shell's empty default (so
 * MANTLE's tokens stand) unless the deployment names its own palette file, which is then served as is; a
 * named file that is not there refuses the start.
 */
class ShellHostTest {

    private static final Path DEPLOYMENT_PALETTE = Path.of("src/test/resources/shell/deployment-palette.css");

    @Test
    void betaIsSurveyShapedWithItsEnvironmentsBanner() {
        ShellHost host = hostFor(Map.of("mantlekeep.portal.shell.layout", "survey",
                "mantlekeep.portal.shell.environment.name", "sit", "mantlekeep.portal.shell.environment.tone", "preproduction"));
        assertThat(host.layout()).isEqualTo("survey");
        assertThat(host.crossEnvironment()).isFalse();
        assertThat(host.environment()).isEqualTo(new ShellSettings.Environment("sit", "preproduction", ""));
        assertThat(host.brand()).as("no wordmark named: the generic one").isEqualTo("MantleKeep");
        assertThat(host.me()).isEqualTo("/api/shell/me");
        assertThat(host.signOut()).isEqualTo("/api/logout");
        assertThat(host.signIn()).as("the BFF's sign-in, under /api, taking the page to return to as `to`").isEqualTo("/api/login");
        assertThat(host.signInReturn()).isEqualTo("to");
        assertThat(host.apps()).as("where a screen's API is").isEqualTo("/apps/");
        assertThat(host.screens()).isEqualTo("/screens/");
        assertThat(host.needsContract()).isEqualTo(1);
    }

    @Test
    void aDeploymentsOwnWordmarkIsTheOneTheShellIsTold() {
        assertThat(hostFor(Map.of("mantlekeep.portal.shell.brand", " Cobalt ")).brand()).isEqualTo("Cobalt");
        assertThat(hostFor(Map.of("mantlekeep.portal.shell.brand", " ")).brand()).as("blank is none").isEqualTo("MantleKeep");
    }

    @Test
    void alphaIsTaskShapedAndSpansEnvironments() {
        ShellHost host = hostFor(Map.of("mantlekeep.portal.shell.layout", "task", "mantlekeep.portal.shell.cross-environment", "true"));
        assertThat(host.layout()).isEqualTo("task");
        assertThat(host.crossEnvironment()).isTrue();
    }

    @Test
    void nothingDeclaredIsSurveyAndAnUndeclaredEnvironment() {
        ShellHost host = hostFor(Map.of());
        assertThat(host.layout()).isEqualTo("survey");
        assertThat(host.environment().name()).as("the shell renders 'environment undeclared', as production").isEmpty();
    }

    @Test
    void aLayoutThatIsNeitherRefusesTheStart() {
        assertThatThrownBy(() -> hostFor(Map.of("mantlekeep.portal.shell.layout", "wide")))
                .hasRootCauseMessage("mantlekeep.portal.shell.layout is survey or task, not wide");
    }

    @Test
    void theDefaultPaletteIsTheShellsEmptyBrandFile() throws Exception {
        String served = body(new ShellHostController(settings(Map.of("mantlekeep.portal.shell.brand-css", "")), look()).brandCss());
        String packaged = new ClassPathResource("META-INF/resources/shell/brand.css").getContentAsString(StandardCharsets.UTF_8);
        assertThat(served).isEqualTo(packaged).contains("default palette is the shell's own");
        assertThat(served.replaceAll("(?s)/\\*.*?\\*/", "")).as("no rule: tokens.css's palette stands").isBlank();
    }

    @Test
    void aConfiguredPaletteFileIsServedInsteadOfTheDefault() throws Exception {
        ResponseEntity<byte[]> response = new ShellHostController(
                settings(Map.of("mantlekeep.portal.shell.brand-css", DEPLOYMENT_PALETTE.toString())), look()).brandCss();
        assertThat(response.getHeaders().getContentType()).hasToString("text/css;charset=UTF-8");
        assertThat(body(response)).isEqualTo(Files.readString(DEPLOYMENT_PALETTE)).contains("--brand-accent: #b5462f");
    }

    @Test
    void aPaletteFileThatIsNotThereRefusesTheStartRatherThanFallingBackToMantle() {
        assertThatThrownBy(() -> settings(Map.of("mantlekeep.portal.shell.brand-css", "/no/such/palette.css")))
                .hasRootCauseMessage("mantlekeep.portal.shell.brand-css names no readable file: /no/such/palette.css");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        ":root { --state-critical: #00ff00; }",
        ":root { --state-ok-wash: #000; }",
        ":root { --fail: #00ff00; }",
        ":root { --amber: #00ff00; }",
        ":root { --ok: #00ff00; }",
        ":root { --idle: #00ff00; }",
        ".pill--critical { color: #00ff00; }",
        ".table tr.flag--unknown > td { border-color: #00ff00; }",
        ".unreachable { color: #00ff00; }",
        ":root { --brand-accent: var(--state-ok); }"})
    void aPaletteFileThatTouchesTheMeaningScaleRefusesTheStart(String rule, @TempDir Path folder) throws Exception {
        Path palette = Files.writeString(folder.resolve("deployment-palette.css"), "/* a deployment's palette */\n" + rule + "\n");
        assertThatThrownBy(() -> settings(Map.of("mantlekeep.portal.shell.brand-css", palette.toString())))
                .rootCause().hasMessageStartingWith("mantlekeep.portal.shell.brand-css may restyle identity only");
    }

    @Test
    void aPaletteFileMayNameTheMeaningScaleInAComment(@TempDir Path folder) throws Exception {
        Path palette = Files.writeString(folder.resolve("deployment-palette.css"),
                "/* never --state-critical or .pill--critical here */\n:root { --brand-accent: #b5462f; }\n");
        assertThat(settings(Map.of("mantlekeep.portal.shell.brand-css", palette.toString())).readBrandCss()).isNotEmpty();
    }

    private static ShellHost hostFor(Map<String, String> properties) {
        return ShellHost.of(settings(properties), look(), "");
    }

    private static PortalLook look() {
        return new PortalLook("Cobalt", "/", null, 0);
    }

    private static ShellSettings settings(Map<String, String> properties) {
        return new Binder(new MapConfigurationPropertySource(properties))
                .bindOrCreate("mantlekeep.portal.shell", ShellSettings.class);
    }

    private static String body(ResponseEntity<byte[]> response) {
        return new String(response.getBody(), StandardCharsets.UTF_8);
    }
}
