package dev.mantlekeep.portal.ui.shell;

import static org.assertj.core.api.Assertions.assertThat;

import dev.mantlekeep.portal.ui.PortalLook;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/**
 * The hosted pages name the deployment's wordmark where the packaged ones name the default: in each page's title and
 * on the refusal page, escaped. A deployment that names none shows the default, MantleKeep.
 */
class HostedShellPagesTest {

    private static final List<String> PAGES = List.of(HostedShellPages.PORTAL, HostedShellPages.SIGN_OUT,
            HostedShellPages.FORBIDDEN);

    @Test
    void aDeploymentThatNamesNoWordmarkShowsTheDefault() {
        HostedShellPages pages = pages(Map.of());
        assertThat(pages.render(HostedShellPages.PORTAL, "")).contains("<title>MantleKeep</title>");
        assertThat(pages.render(HostedShellPages.SIGN_OUT, "")).contains("<title>Signing out · MantleKeep</title>");
        assertThat(pages.render(HostedShellPages.FORBIDDEN, "")).contains("<title>Not available · MantleKeep</title>")
                .contains("<p class=\"caption\">MantleKeep</p>");
    }

    @Test
    void aDeploymentsOwnWordmarkReplacesTheDefaultOnEveryPageEscaped() {
        HostedShellPages pages = pages(Map.of("mantlekeep.portal.shell.brand", "Cobalt & <Co>"));
        for (String page : PAGES) {
            assertThat(pages.render(page, "")).as(page).contains("Cobalt &amp; &lt;Co&gt;").doesNotContain("MantleKeep")
                    .doesNotContain("<Co>");
        }
        assertThat(pages.render(HostedShellPages.FORBIDDEN, "")).contains("<title>Not available · Cobalt &amp; &lt;Co&gt;</title>")
                .contains("<p class=\"caption\">Cobalt &amp; &lt;Co&gt;</p>");
    }

    private static HostedShellPages pages(Map<String, String> properties) {
        ShellSettings settings = new Binder(new MapConfigurationPropertySource(properties))
                .bindOrCreate("mantlekeep.portal.shell", ShellSettings.class);
        return new HostedShellPages(new PortalLook("Cobalt", "/", null, 0), settings, ShellVersion.packaged());
    }
}
