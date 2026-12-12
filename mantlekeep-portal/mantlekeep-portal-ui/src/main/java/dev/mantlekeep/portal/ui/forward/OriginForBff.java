package dev.mantlekeep.portal.ui.forward;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import org.springframework.cloud.gateway.server.mvc.filter.HttpHeadersFilter.RequestHttpHeadersFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.function.ServerRequest;

/**
 * Tells the BFF the origin the BROWSER used, so what the BFF builds from the request (Keycloak's redirect_uri, where
 * sign-out returns to, the sign-in's return) names this UI app's address and not the BFF's own: the one origin is the whole
 * point of the split. Whatever forwarded headers a caller sent are dropped first; what is sent is this app's own reading of
 * the request, after it has honoured its edge's headers (a trusted proxy's only). The BFF believes these headers from this
 * app and nobody else ({@code mantlekeep.portal.trusted-proxies} there).
 */
@Component
public class OriginForBff implements RequestHttpHeadersFilter, Ordered {

    private static final List<String> CALLER_CLAIMS = List.of("forwarded", "x-forwarded-host", "x-forwarded-proto",
            "x-forwarded-port", "x-forwarded-prefix");

    @Override
    public HttpHeaders apply(HttpHeaders incoming, ServerRequest request) {
        HttpHeaders outgoing = HttpHeaders.copyOf(incoming);
        incoming.headerNames().stream().filter(name -> CALLER_CLAIMS.contains(name.toLowerCase(Locale.ROOT)))
                .forEach(outgoing::remove);
        HttpServletRequest browser = request.servletRequest();
        boolean defaultPort = browser.getServerPort() == ("https".equals(browser.getScheme()) ? 443 : 80);
        outgoing.set("X-Forwarded-Proto", browser.getScheme());
        outgoing.set("X-Forwarded-Host", browser.getServerName() + (defaultPort ? "" : ":" + browser.getServerPort()));
        if (!browser.getContextPath().isEmpty()) {
            outgoing.set("X-Forwarded-Prefix", browser.getContextPath());
        }
        return outgoing;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 1;
    }
}
