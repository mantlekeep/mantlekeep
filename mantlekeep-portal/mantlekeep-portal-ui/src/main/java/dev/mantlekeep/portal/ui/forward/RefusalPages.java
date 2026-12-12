package dev.mantlekeep.portal.ui.forward;

import dev.mantlekeep.portal.ui.PortalLook;
import dev.mantlekeep.portal.ui.Routes;
import dev.mantlekeep.portal.ui.headers.ShellContentSecurityPolicy;
import dev.mantlekeep.portal.ui.shell.HostedShellPages;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The BFF answers a refusal in JSON only (401 signed out, 403 not open to you). A person who TYPES a child's address
 * (a browser's GET for HTML under {@code /apps}) must not be shown that JSON, so this UI app turns the two into
 * what the shell shows: 401 into the sign-in, coming back to that page; 403 into the shell's "not open to you" page.
 * Only the BFF's OWN refusals (marked) are turned: a child's own 401 or 403 is passed on untouched, never looped through
 * the sign-in. Everything else, and every call that is not a page, passes through untouched.
 */
@Component
public final class RefusalPages extends OncePerRequestFilter {

    private final HostedShellPages pages;
    private final String policy;

    public RefusalPages(HostedShellPages pages, PortalLook look) {
        this.pages = pages;
        this.policy = ShellContentSecurityPolicy.forSignOutOrigin(look.signOutOrigin());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        boolean page = HttpMethod.GET.matches(request.getMethod()) || HttpMethod.HEAD.matches(request.getMethod());
        return !Routes.apps(request) || !page || !asksForAPage(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        RefusalCatcher caught = new RefusalCatcher(response);
        chain.doFilter(request, caught);
        if (caught.refusal() != 0 && !caught.portalRefusal()) {
            caught.replay(response); // a child's own refusal, in its own words
        } else if (caught.refusal() == HttpServletResponse.SC_UNAUTHORIZED) {
            String query = request.getQueryString();
            String back = request.getRequestURI() + (query == null ? "" : "?" + query);
            response.reset();
            response.sendRedirect(request.getContextPath() + "/api/login?to=" + URLEncoder.encode(back, StandardCharsets.UTF_8));
        } else if (caught.refusal() == HttpServletResponse.SC_FORBIDDEN) {
            response.reset();
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setHeader("Content-Security-Policy", policy);
            response.setContentType("text/html;charset=UTF-8");
            response.getOutputStream().write(pages.render(HostedShellPages.FORBIDDEN, request.getContextPath())
                    .getBytes(StandardCharsets.UTF_8));
        }
    }

    /** A browser's page request: it names HTML, and not only "anything". */
    private static boolean asksForAPage(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains(MediaType.TEXT_HTML_VALUE);
    }
}
