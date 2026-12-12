package dev.mantlekeep.portal.bff.proxy;

import dev.mantlekeep.portal.bff.logging.LogText;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenIssuer;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.servlet.function.HandlerFilterFunction;
import org.springframework.web.servlet.function.HandlerFunction;
import org.springframework.web.servlet.function.ServerRequest;
import org.springframework.web.servlet.function.ServerResponse;

/**
 * On ONE child's route only: gets that child's token (from its issuer) for the signed-in person and hands it to
 * {@link ChildTokenHeaderFilter}. No token, no call: a person who must sign in again gets a 401, a refused
 * exchange a 502, and the child is never reached without the token it expects.
 */
final class ChildTokenRelay implements HandlerFilterFunction<ServerResponse, ServerResponse> {

    private static final Logger LOG = LoggerFactory.getLogger(ChildTokenRelay.class);

    private final ChildApp child;
    private final ChildTokenIssuer issuer;

    ChildTokenRelay(ChildApp child, ChildTokenIssuer issuer) {
        this.child = child;
        this.issuer = issuer;
    }

    @Override
    public ServerResponse filter(ServerRequest request, HandlerFunction<ServerResponse> next) throws Exception {
        Authentication person = request.principal()
                .filter(Authentication.class::isInstance).map(Authentication.class::cast).orElse(null);
        if (person == null) {
            return ServerResponse.status(HttpStatus.UNAUTHORIZED).build();
        }
        String token;
        try {
            token = issuer.accessTokenFor(child, person);
        } catch (ChildTokenUnavailableException e) {
            // The message names the child and an OAuth error code: never a token or a response body.
            LOG.warn("child {} not called: {}", child.id(), LogText.of(e.getMessage()));
            return ServerResponse.status(e.reason() == ChildTokenUnavailableException.Reason.SIGN_IN_AGAIN
                    ? HttpStatus.UNAUTHORIZED : HttpStatus.BAD_GATEWAY).build();
        }
        request.attributes().put(ChildTokenHeaderFilter.CHILD_TOKEN, token);
        return next.handle(request);
    }
}
