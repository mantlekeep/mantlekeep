package dev.mantlekeep.portal.ui.shell;

import dev.mantlekeep.portal.ui.PortalLook;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * The shell's hosted pages (packaged into the jar at {@code META-INF/resources/shell/}), served for the path the
 * portal is reached under. Every shell file they name moves to this build's versioned root
 * ({@code /shell/<version>/}, kept a year by the browser: {@link ShellFilesConfiguration}); under an edge's subpath
 * (the request's context path, e.g. {@code /alpha}) every same-origin address in them — the shell's files,
 * the home link — moves under it too. A page that names the portal it is refused or served in ({@code <!--in-portal-->})
 * gets this portal's label there. Each names the default wordmark ({@link ShellSettings#DEFAULT_BRAND}) where it names
 * the deployment, and gets this deployment's there. {@code host.json} is written from settings, not packaged ({@link ShellHost}).
 */
@Component
public class HostedShellPages {

    public static final String PORTAL = "portal.html";
    public static final String SIGN_OUT = "sign-out.html";
    public static final String FORBIDDEN = "forbidden.html";

    /** An attribute naming a shell file, or the home link: {@code ="/shell/…"} and {@code href="/"}. */
    private static final Pattern PAGE_ADDRESS = Pattern.compile("(=\")(/shell/|/\")");

    /** Where a page names this portal: "This is not open to you<!--in-portal-->" reads "... in Alpha". */
    private static final String IN_PORTAL = "<!--in-portal-->";

    private final Map<String, String> files;
    private final ShellVersion version;

    public HostedShellPages(PortalLook look, ShellSettings settings, ShellVersion version) {
        this.version = version;
        String inPortal = " in " + HtmlUtils.htmlEscape(look.label());
        String brand = HtmlUtils.htmlEscape(settings.brand());
        this.files = Stream.of(PORTAL, SIGN_OUT, FORBIDDEN).collect(Collectors.toUnmodifiableMap(name -> name,
                name -> read(name).replace(IN_PORTAL, inPortal).replace(ShellSettings.DEFAULT_BRAND, brand)));
    }

    /** A hosted page for a portal reached under {@code contextPath} ("" when direct). */
    public String render(String name, String contextPath) {
        String file = files.get(name);
        if (file == null) {
            throw new IllegalArgumentException("not a hosted shell file: " + name);
        }
        return PAGE_ADDRESS.matcher(file).replaceAll(match -> Matcher.quoteReplacement(match.group(1)
                + (match.group(2).equals("/shell/") ? version.root(contextPath) : contextPath + match.group(2))));
    }

    private static String read(String name) {
        String path = "META-INF/resources/shell/" + name;
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("the shell's " + name + " is missing from the jar: " + path, e);
        }
    }
}
