package dev.mantlekeep.portal.bff.forwarded;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import java.util.Collection;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.ForwardedHeaderFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Honours {@code Forwarded} / {@code X-Forwarded-*} (Prefix, Proto, Host, Port) ONLY on a connection from a
 * trusted proxy: the edge that serves this portal under a subpath (a gateway or reverse proxy).
 * There the prefix becomes the request's context path, so the login redirect, the cookie path and every link
 * are built under it. From anyone else the headers are removed before anything reads them: a direct
 * caller cannot move the portal's redirects, cookies or links by claiming a prefix or host.
 * A prefix that is not a plain path (segments of letters, digits and {@code . _ ~ -}) is never trusted.
 */
public final class TrustedProxyForwardedHeaderFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(TrustedProxyForwardedHeaderFilter.class);
    private static final Pattern PLAIN_PREFIX = Pattern.compile("(/[A-Za-z0-9._~-]+)*/?");

    private final Set<InetAddress> trustedProxies;
    private final ForwardedHeaderFilter applying = new ForwardedHeaderFilter();
    private final ForwardedHeaderFilter removing = new ForwardedHeaderFilter();

    public TrustedProxyForwardedHeaderFilter(Collection<String> trustedProxies) {
        this.trustedProxies = trustedProxies.stream().map(String::strip).filter(address -> !address.isEmpty())
                .map(TrustedProxyForwardedHeaderFilter::address).collect(Collectors.toUnmodifiableSet());
        this.removing.setRemoveOnly(true);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean trusted = fromTrustedProxy(request) && plainPrefix(request);
        (trusted ? applying : removing).doFilter(request, response, chain);
    }

    // Like ForwardedHeaderFilter itself: an async or error dispatch must see the same (wrapped) request.
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    private boolean fromTrustedProxy(HttpServletRequest request) {
        try {
            return trustedProxies.contains(InetAddress.ofLiteral(request.getRemoteAddr()));
        } catch (IllegalArgumentException notALiteral) {
            return false;
        }
    }

    private static boolean plainPrefix(HttpServletRequest request) {
        String prefix = request.getHeader("X-Forwarded-Prefix");
        if (prefix == null || PLAIN_PREFIX.matcher(prefix).matches()) {
            return true;
        }
        LOG.warn("ignored the forwarded headers of a request whose X-Forwarded-Prefix is not a plain path");
        return false;
    }

    private static InetAddress address(String literal) {
        try {
            return InetAddress.ofLiteral(literal);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("a trusted proxy is an IP address, not a name: " + literal, e);
        }
    }
}
