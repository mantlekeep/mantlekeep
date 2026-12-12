package dev.mantlekeep.portal.ui;

import static org.assertj.core.api.Assertions.assertThat;

import dev.mantlekeep.portal.ui.forward.OriginForBff;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.function.ServerRequest;

/** The BFF is told the origin the browser used, so Keycloak's redirect_uri and the sign-out return name the UI app, not the BFF. */
class OriginForBffTest {

    private final OriginForBff filter = new OriginForBff();

    private static ServerRequest request(String scheme, String host, int port, String contextPath) {
        MockHttpServletRequest servlet = new MockHttpServletRequest("GET", contextPath + "/api/shell/me");
        servlet.setScheme(scheme);
        servlet.setServerName(host);
        servlet.setServerPort(port);
        servlet.setContextPath(contextPath);
        return ServerRequest.create(servlet, List.<HttpMessageConverter<?>>of());
    }

    @Test
    void theBrowsersOriginIsTold() {
        HttpHeaders out = filter.apply(new HttpHeaders(), request("http", "127.0.0.1", 38400, ""));
        assertThat(out.getFirst("X-Forwarded-Host")).isEqualTo("127.0.0.1:38400");
        assertThat(out.getFirst("X-Forwarded-Proto")).isEqualTo("http");
        assertThat(out.containsHeader("X-Forwarded-Prefix")).isFalse();
    }

    @Test
    void aDefaultPortIsNotSpelledOutAndAnEdgesSubpathIsTold() {
        HttpHeaders out = filter.apply(new HttpHeaders(), request("https", "portal.example", 443, "/cobalt"));
        assertThat(out.getFirst("X-Forwarded-Host")).isEqualTo("portal.example");
        assertThat(out.getFirst("X-Forwarded-Proto")).isEqualTo("https");
        assertThat(out.getFirst("X-Forwarded-Prefix")).isEqualTo("/cobalt");
    }

    @Test
    void whatACallerClaimedIsNeverPassedOn() {
        HttpHeaders claimed = new HttpHeaders();
        claimed.set("X-Forwarded-Host", "evil.example");
        claimed.set("X-Forwarded-Prefix", "/evil");
        claimed.set("Forwarded", "host=evil.example");
        claimed.set("Accept", "application/json");
        HttpHeaders out = filter.apply(claimed, request("http", "127.0.0.1", 38400, ""));
        assertThat(out.get("X-Forwarded-Host")).containsExactly("127.0.0.1:38400");
        assertThat(out.containsHeader("X-Forwarded-Prefix")).isFalse();
        assertThat(out.containsHeader("Forwarded")).isFalse();
        assertThat(out.getFirst("Accept")).isEqualTo("application/json");
    }
}
