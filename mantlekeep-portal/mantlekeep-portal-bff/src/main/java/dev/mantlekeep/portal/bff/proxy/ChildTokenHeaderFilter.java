package dev.mantlekeep.portal.bff.proxy;

import org.springframework.cloud.gateway.server.mvc.filter.HttpHeadersFilter.RequestHttpHeadersFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.function.ServerRequest;

/**
 * The LAST header filter on a proxied request, after {@link ChildRequestHeadersFilter} has stripped every
 * inbound Authorization: sets {@code Authorization: Bearer} to the token {@link ChildTokenRelay} exchanged
 * for THIS child's route. No exchanged token on the request, no Authorization header at all.
 */
@Component
public class ChildTokenHeaderFilter implements RequestHttpHeadersFilter, Ordered {

    /** Request attribute holding the exchanged token; set only by the child's own route, server side. */
    static final String CHILD_TOKEN = ChildTokenHeaderFilter.class.getName() + ".childToken";

    @Override
    public HttpHeaders apply(HttpHeaders outgoing, ServerRequest request) {
        request.attribute(CHILD_TOKEN).ifPresent(token -> outgoing.setBearerAuth(token.toString()));
        return outgoing;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
