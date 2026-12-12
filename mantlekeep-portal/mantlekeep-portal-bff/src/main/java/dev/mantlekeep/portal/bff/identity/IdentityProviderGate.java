package dev.mantlekeep.portal.bff.identity;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Fail closed while the identity provider has not been resolved: a request that needs a person is answered 503
 * {@code identity provider unavailable} with Retry-After, never the shell, never a fallback identity. The public paths
 * (health, the shell's static files, the child-token keys) hold no person and are still served.
 */
public final class IdentityProviderGate extends OncePerRequestFilter {

    private static final String RETRY_AFTER_SECONDS = "5";
    private static final byte[] REFUSAL = "{\"error\":\"identity provider unavailable\"}".getBytes(StandardCharsets.UTF_8);

    private final LazyClientRegistrations registrations;
    private final RequestMatcher publicPaths;

    public IdentityProviderGate(LazyClientRegistrations registrations, RequestMatcher publicPaths) {
        this.registrations = registrations;
        this.publicPaths = publicPaths;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (registrations.resolved() || publicPaths.matches(request)) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setHeader(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getOutputStream().write(REFUSAL);
    }
}
