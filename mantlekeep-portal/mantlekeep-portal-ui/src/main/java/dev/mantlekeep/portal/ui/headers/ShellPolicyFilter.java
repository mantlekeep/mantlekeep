package dev.mantlekeep.portal.ui.headers;

import dev.mantlekeep.portal.ui.PortalLook;
import dev.mantlekeep.portal.ui.Routes;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Puts the shell's strict policy on every page and file this UI app serves itself: the shell, the hosted pages and the
 * screens. What it only forwards (the BFF's {@code /api} and {@code /apps}, a child's own pages) carries its owner's
 * headers, never this one: a child's page is not the shell's.
 */
@Component
public final class ShellPolicyFilter extends OncePerRequestFilter {

    private final String policy;

    public ShellPolicyFilter(PortalLook look) {
        this.policy = ShellContentSecurityPolicy.forSignOutOrigin(look.signOutOrigin());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return Routes.forwarded(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Content-Security-Policy", policy);
        chain.doFilter(request, response);
    }
}
