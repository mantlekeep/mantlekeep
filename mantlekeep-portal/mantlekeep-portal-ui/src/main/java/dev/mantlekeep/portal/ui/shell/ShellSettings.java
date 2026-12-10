package dev.mantlekeep.portal.ui.shell;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * How this deployment's shell looks ({@code mantlekeep.portal.shell}): the wordmark, the environment banner, the
 * layout, and the brand's palette file. Deployment state, the same for everybody: never a viewer's choice and
 * never a page's.
 *
 * @param brand            the wordmark ({@value #DEFAULT_BRAND} unless the deployment names another)
 * @param environment      the banner; a blank name renders "environment undeclared", painted as production
 * @param crossEnvironment true for a portal that spans environments (Alpha): one banner would name only one
 * @param layout           {@code survey} (full width, the default) or {@code task} (one reading column)
 * @param brandCss         the deployment's own palette file (a path), served as {@code /shell/brand.css}
 *                         in place of MANTLE's
 */
@ConfigurationProperties("mantlekeep.portal.shell")
public record ShellSettings(String brand, @Nullable Environment environment, boolean crossEnvironment, String layout,
        @Nullable String brandCss) {

    /** The wordmark of a deployment that names none; the packaged pages name it, and the host puts the deployment's in. */
    public static final String DEFAULT_BRAND = "MantleKeep";

    /** The banner as the deployment declared it; the shell decides the tone (an unknown one is production). */
    public record Environment(String name, String tone, String label) {
        public Environment {
            name = name == null ? "" : name.strip();
            tone = tone == null ? "" : tone.strip();
            label = label == null ? "" : label.strip();
        }
    }

    public ShellSettings {
        brand = brand == null || brand.isBlank() ? DEFAULT_BRAND : brand.strip();
        environment = environment == null ? new Environment("", "", "") : environment;
        layout = layout == null || layout.isBlank() ? "survey" : layout.strip();
        if (!layout.equals("survey") && !layout.equals("task")) {
            throw new IllegalArgumentException("mantlekeep.portal.shell.layout is survey or task, not " + layout);
        }
        // A palette that quietly fell back to MANTLE would ship and be blamed on the theme, not on the path.
        brandCss = brandCss == null || brandCss.isBlank() ? null : brandCss.strip();
        if (brandCss != null && !Files.isReadable(Path.of(brandCss))) {
            throw new IllegalArgumentException("mantlekeep.portal.shell.brand-css names no readable file: " + brandCss);
        }
        if (brandCss != null) {
            BrandPalette.requireIdentityOnly(new String(read(brandCss), StandardCharsets.UTF_8), brandCss);
        }
    }

    /** The configured palette's bytes, or null for MANTLE's default (the shell's own brand.css). */
    public byte @Nullable [] readBrandCss() {
        return brandCss == null ? null : read(brandCss);
    }

    private static byte[] read(String path) {
        try {
            return Files.readAllBytes(Path.of(path));
        } catch (IOException e) {
            throw new UncheckedIOException("could not read the brand palette " + path, e);
        }
    }
}
