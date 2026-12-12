package dev.mantlekeep.portal.bff.proxy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.cloud.gateway.server.mvc.filter.HttpHeadersFilter.RequestHttpHeadersFilter;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.function.ServerRequest;

/**
 * The child's token is set AFTER every inbound Authorization is stripped: the header filters run in the
 * order Gateway Server MVC reads them (ObjectProvider.orderedStream()), whatever order they were declared in.
 */
class ChildHeaderFilterOrderTest {

    @Test
    void aBrowserSentAuthorizationNeverReachesTheChildOnlyItsExchangedToken() {
        HttpHeaders incoming = new HttpHeaders();
        incoming.set(HttpHeaders.AUTHORIZATION, "Bearer forged-by-the-browser");

        HttpHeaders outgoing = applyInGatewayOrder(incoming, request("exchanged-for-stub"));

        assertThat(outgoing.get(HttpHeaders.AUTHORIZATION)).containsExactly("Bearer exchanged-for-stub");
    }

    @Test
    void aChildWithoutAnExchangedTokenGetsNoAuthorizationAtAll() {
        HttpHeaders incoming = new HttpHeaders();
        incoming.set(HttpHeaders.AUTHORIZATION, "Bearer forged-by-the-browser");

        HttpHeaders outgoing = applyInGatewayOrder(incoming, request(null));

        assertThat(outgoing.containsHeader(HttpHeaders.AUTHORIZATION)).isFalse();
    }

    /** Registered token-first on purpose: only the declared order may put the strip before the set. */
    private static HttpHeaders applyInGatewayOrder(HttpHeaders incoming, ServerRequest request) {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.setDependencyComparator(AnnotationAwareOrderComparator.INSTANCE);
        beans.registerSingleton("childTokenHeaderFilter", new ChildTokenHeaderFilter());
        beans.registerSingleton("childRequestHeadersFilter", new ChildRequestHeadersFilter("SESSION"));
        List<RequestHttpHeadersFilter> filters = beans.getBeanProvider(RequestHttpHeadersFilter.class).orderedStream().toList();
        HttpHeaders headers = incoming;
        for (RequestHttpHeadersFilter filter : filters) {
            headers = filter.apply(headers, request);
        }
        return headers;
    }

    private static ServerRequest request(String exchangedToken) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/apps/stub/echo");
        if (exchangedToken != null) {
            servletRequest.setAttribute(ChildTokenHeaderFilter.CHILD_TOKEN, exchangedToken);
        }
        return ServerRequest.create(servletRequest, List.of());
    }
}
