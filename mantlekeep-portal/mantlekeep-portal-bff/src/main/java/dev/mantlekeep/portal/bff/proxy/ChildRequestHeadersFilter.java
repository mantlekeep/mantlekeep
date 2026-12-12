package dev.mantlekeep.portal.bff.proxy;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.server.mvc.filter.HttpHeadersFilter.RequestHttpHeadersFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.function.ServerRequest;

/**
 * Runs next to last on every proxied request (only {@link ChildTokenHeaderFilter} runs after it, to set
 * the child's own token): drops any identity a caller claims in a header (the BFF trusts
 * nothing upstream), any browser-sent Authorization, and the BFF's own session and CSRF cookies and CSRF
 * header, so a child never sees the shell's session id or CSRF token; then names the child's subpath in X-Forwarded-Prefix
 * and, in X-Mantle-Shell, where this portal's shell is for this build ({@code /alpha/shell/<version>/}): the child
 * links the frame from there, so the browser keeps it a year.
 */
@Component
public class ChildRequestHeadersFilter implements RequestHttpHeadersFilter, Ordered {

    private static final Set<String> IDENTITY_HEADERS = Set.of(
            "authorization", "proxy-authorization", "x-forwarded-user", "x-forwarded-email",
            "x-forwarded-preferred-username", "x-forwarded-groups", "x-forwarded-access-token",
            "x-remote-user", "remote-user", "x-user", "x-userinfo", "x-id-token", "x-mantle-user", "x-mantle-on-behalf-of",
            "x-caller");
    private static final String AUTH_REQUEST_PREFIX = "x-auth-request-";
    private static final String CSRF_COOKIE = "XSRF-TOKEN";
    /** The header a UI-only component sends its CSRF token in: checked by the BFF, never the child's. */
    private static final String CSRF_HEADER = "x-xsrf-token";
    /** Request attribute the child's route sets to its subpath, e.g. /apps/stub. */
    static final String CHILD_PREFIX = ChildRequestHeadersFilter.class.getName() + ".childPrefix";
    /**
     * Where the portal's shell is was once said to the child in this header. The UI app serves the shell and this BFF cannot
     * know its version, so it says nothing; a child uses the plain {@code /<portal>/shell/}. A browser's own is still removed.
     */
    static final String SHELL_HEADER = "X-Mantle-Shell";

    private final Set<String> shellCookies;

    public ChildRequestHeadersFilter(@Value("${server.servlet.session.cookie.name:SESSION}") String sessionCookieName) {
        this.shellCookies = Set.of(sessionCookieName, CSRF_COOKIE);
    }

    @Override
    public HttpHeaders apply(HttpHeaders incoming, ServerRequest request) {
        HttpHeaders outgoing = HttpHeaders.copyOf(incoming);
        for (String name : incoming.headerNames()) {
            String lower = name.toLowerCase(Locale.ROOT);
            if (IDENTITY_HEADERS.contains(lower) || lower.startsWith(AUTH_REQUEST_PREFIX) || lower.equals(CSRF_HEADER)
                    || lower.equals(SHELL_HEADER.toLowerCase(Locale.ROOT))) {
                outgoing.remove(name);
            }
        }
        List<String> cookieHeaders = outgoing.remove(HttpHeaders.COOKIE);
        if (cookieHeaders != null) {
            String childCookies = withoutShellCookies(cookieHeaders);
            if (!childCookies.isEmpty()) {
                outgoing.set(HttpHeaders.COOKIE, childCookies);
            }
        }
        request.attribute(CHILD_PREFIX).ifPresent(prefix -> outgoing.set("X-Forwarded-Prefix", prefix.toString()));
        return outgoing;
    }

    private String withoutShellCookies(List<String> cookieHeaders) {
        return cookieHeaders.stream()
                .flatMap(header -> Arrays.stream(header.split(";")))
                .map(String::strip)
                .filter(pair -> !pair.isEmpty() && !shellCookies.contains(cookieName(pair)))
                .collect(Collectors.joining("; "));
    }

    private static String cookieName(String pair) {
        int equals = pair.indexOf('=');
        return equals < 0 ? pair : pair.substring(0, equals).strip();
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 1;
    }
}
