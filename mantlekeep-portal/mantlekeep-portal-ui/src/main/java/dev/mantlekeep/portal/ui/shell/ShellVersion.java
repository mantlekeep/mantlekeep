package dev.mantlekeep.portal.ui.shell;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;

/**
 * The packaged shell's version: a content hash of its files, written by the build ({@code META-INF/mantle/shell-version}).
 * The shell is served under {@code /shell/<version>/}, kept a year by the browser: a changed file is a new version.
 */
public record ShellVersion(String id) {

    static final String RESOURCE = "META-INF/mantle/shell-version";
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{12}");

    public ShellVersion {
        if (id == null || !HASH.matcher(id).matches()) {
            throw new IllegalArgumentException("a shell version is 12 lowercase hex characters, not " + id);
        }
    }

    /** The version this jar was built with; refuses to start without one (a build that skipped it would cache stale files). */
    public static ShellVersion packaged() {
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
            return new ShellVersion(new String(in.readAllBytes(), StandardCharsets.UTF_8).strip());
        } catch (IOException e) {
            throw new UncheckedIOException("no " + RESOURCE + " in the jar: is the portal shell's jar on the classpath?", e);
        }
    }

    /** The shell's root for a portal reached under {@code browserPath} ("" when direct): {@code /alpha/shell/<id>/}. */
    public String root(String browserPath) {
        return browserPath + "/shell/" + id + "/";
    }
}
