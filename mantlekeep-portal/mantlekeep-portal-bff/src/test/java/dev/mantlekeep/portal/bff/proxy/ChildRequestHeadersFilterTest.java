package dev.mantlekeep.portal.bff.proxy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.function.ServerRequest;

class ChildRequestHeadersFilterTest {

    private final ChildRequestHeadersFilter filter = new ChildRequestHeadersFilter("SESSION");

    @Test
    void claimedIdentitiesAndBrowserAuthorizationNeverReachTheChild() {
        HttpHeaders incoming = new HttpHeaders();
        incoming.set("X-Forwarded-User", "attacker");
        incoming.set("x-forwarded-email", "attacker@evil.invalid");
        incoming.set("X-Auth-Request-Preferred-Username", "attacker");
        incoming.set("X-Mantle-User", "attacker");
        incoming.set("X-Mantle-On-Behalf-Of", "attacker");
        incoming.set("Authorization", "Bearer forged");
        incoming.set("Accept", "application/json");

        HttpHeaders outgoing = filter.apply(incoming, request(null));

        assertThat(outgoing.headerNames()).containsExactly("Accept");
    }

    @Test
    void theShellSessionAndCsrfCookiesAreRemovedTheChildsOwnAreKept() {
        HttpHeaders incoming = new HttpHeaders();
        incoming.set("Cookie", "SESSION=abc; child_session=keep-me; XSRF-TOKEN=t0k3n");

        HttpHeaders outgoing = filter.apply(incoming, request(null));

        assertThat(outgoing.get("Cookie")).isEqualTo(List.of("child_session=keep-me"));
    }

    @Test
    void onlyShellCookiesMeansNoCookieHeaderAtAll() {
        HttpHeaders incoming = new HttpHeaders();
        incoming.set("Cookie", "SESSION=abc; XSRF-TOKEN=t0k3n");

        assertThat(filter.apply(incoming, request(null)).containsHeader("Cookie")).isFalse();
    }

    @Test
    void theChildIsToldItsSubpathOverAnyClaimedPrefix() {
        HttpHeaders incoming = new HttpHeaders();
        incoming.set("X-Forwarded-Prefix", "/apps/other");

        HttpHeaders outgoing = filter.apply(incoming, request("/apps/stub"));

        assertThat(outgoing.get("X-Forwarded-Prefix")).isEqualTo(List.of("/apps/stub"));
    }

    @Test
    void aClaimedShellAddressNeverReachesAChildAndTheBffNamesNoneItself() {
        HttpHeaders incoming = new HttpHeaders();
        incoming.set("X-Mantle-Shell", "https://evil.invalid/shell/");

        assertThat(filter.apply(incoming, request(null)).containsHeader("X-Mantle-Shell")).isFalse();
        assertThat(filter.apply(incoming, request("/alpha/apps/stub")).containsHeader("X-Mantle-Shell"))
                .as("the UI app serves the shell and the BFF cannot know its version: it says nothing").isFalse();
    }

    private static ServerRequest request(String childPrefix) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/apps/stub/echo");
        if (childPrefix != null) {
            servletRequest.setAttribute(ChildRequestHeadersFilter.CHILD_PREFIX, childPrefix);
        }
        return ServerRequest.create(servletRequest, List.of());
    }
}
