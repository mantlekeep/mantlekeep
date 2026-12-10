package dev.mantlekeep.portal.ui.shell;

import dev.mantlekeep.portal.ui.PortalLook;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * This deployment's root IS its portal's home: the shell's Overview page, or, when the look's home is a
 * screen (e.g. My apps), a redirect to it. Then the shell's other hosted
 * pages, each served for the path the portal is reached under ({@link HostedShellPages}); host.json and
 * brand.css are {@link ShellHostController}'s.
 * Each also answers under the versioned {@code /shell/<version>/} the shell's modules link from (sign-out.html), so it is
 * always this host's rendered page, never the packaged file. The shell's scripts, styles and icon stay static files
 * ({@link ShellFilesConfiguration}). Transport only.
 */
@Controller
public class ShellPageController {

    private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    private final HostedShellPages pages;
    private final PortalLook look;

    public ShellPageController(HostedShellPages pages, PortalLook look) {
        this.pages = pages;
        this.look = look;
    }

    /** The portal's root: the Overview page, or a redirect to the component page the manifest names as home. */
    @GetMapping("/")
    public ResponseEntity<String> root(HttpServletRequest request) {
        if (look.homeIsShellPage()) {
            return page(HostedShellPages.PORTAL, request);
        }
        return ResponseEntity.status(302).location(URI.create(request.getContextPath() + look.homePath())).build();
    }

    @GetMapping({"/shell/" + HostedShellPages.PORTAL, "/shell/{version}/" + HostedShellPages.PORTAL})
    public ResponseEntity<String> portal(HttpServletRequest request) {
        return page(HostedShellPages.PORTAL, request);
    }

    @GetMapping({"/shell/" + HostedShellPages.SIGN_OUT, "/shell/{version}/" + HostedShellPages.SIGN_OUT})
    public ResponseEntity<String> signOut(HttpServletRequest request) {
        return page(HostedShellPages.SIGN_OUT, request);
    }

    @GetMapping({"/shell/" + HostedShellPages.FORBIDDEN, "/shell/{version}/" + HostedShellPages.FORBIDDEN})
    public ResponseEntity<String> forbidden(HttpServletRequest request) {
        return page(HostedShellPages.FORBIDDEN, request);
    }

    private ResponseEntity<String> page(String name, HttpServletRequest request) {
        return ResponseEntity.ok().contentType(HTML).body(pages.render(name, request.getContextPath()));
    }
}
