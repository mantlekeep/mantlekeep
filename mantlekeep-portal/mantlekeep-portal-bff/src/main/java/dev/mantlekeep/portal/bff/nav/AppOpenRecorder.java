package dev.mantlekeep.portal.bff.nav;

import dev.mantlekeep.portal.bff.logging.LogText;
import dev.mantlekeep.portal.bff.portal.PortalAccess;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * Records the app a person opens ("Your apps"), server side, so a phone and a desk agree: a page of an app
 * (a browser's GET for HTML) that the portal served them, after the response, off the request's thread. Runs inside
 * the security chain, so only a request the portal allowed gets here; {@link PersonNav#opened} then keeps it only
 * while it is one of the person's apps.
 */
public class AppOpenRecorder extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(AppOpenRecorder.class);

    private final PortalAccess portal;
    private final PersonNav personNav;

    public AppOpenRecorder(PortalAccess portal, PersonNav personNav) {
        this.portal = portal;
        this.personNav = personNav;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication person = SecurityContextHolder.getContext().getAuthentication();
        chain.doFilter(request, response);
        if (person == null || !person.isAuthenticated() || !"GET".equals(request.getMethod())
                || response.getStatus() >= 400 || !asksForAPage(request)) {
            return;
        }
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        Optional<String> app = portal.appOpenedBy(path);
        app.ifPresent(href -> Thread.ofVirtual().start(() -> {
            try {
                personNav.opened(person, href);
            } catch (RuntimeException failed) {
                LOG.warn("your apps: {}'s open of {} not recorded: {}", LogText.of(person.getName()), LogText.of(href), LogText.of(failed.getMessage()));
            }
        }));
    }

    private static boolean asksForAPage(HttpServletRequest request) {
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null && accept.contains(MediaType.TEXT_HTML_VALUE);
    }
}
