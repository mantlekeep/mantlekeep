package dev.mantlekeep.portal.bff.security;

import dev.mantlekeep.portal.bff.portal.KnownOpens;
import dev.mantlekeep.portal.bff.portal.PersonRoles;
import dev.mantlekeep.portal.bff.portal.PortalAccess;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.web.util.UrlPathHelper;

/**
 * The portal's rules as request checks: hiding a link is never the control, so a typed URL the person's
 * roles do not open is refused here (403). Not signed in is still a sign-in, never a 403.
 */
final class PortalAuthorization {

    private static final AuthenticationTrustResolver TRUST = new AuthenticationTrustResolverImpl();

    private PortalAuthorization() {}

    /** Any page or API of this portal: signed in, and allowed to enter it. */
    static AuthorizationManager<RequestAuthorizationContext> entry(PortalAccess access) {
        return (authentication, context) -> decide(authentication, person -> access.mayEnter(PersonRoles.of(person)));
    }

    /**
     * A child path: allowed to enter, and the most specific view naming the path opens to the person, by the groups
     * and by what the child last answered them ({@code opens}, from memory: a request never waits on a child).
     */
    static AuthorizationManager<RequestAuthorizationContext> childPath(PortalAccess access, KnownOpens opens) {
        return (authentication, context) -> {
            // The decoded path, as the child will read it: %61pprovals is /approvals.
            String path = UrlPathHelper.defaultInstance.getPathWithinApplication(context.getRequest());
            return decide(authentication, person -> access.mayRequest(path, PersonRoles.of(person), opens.lastFor(person)));
        };
    }

    private static AuthorizationDecision decide(Supplier<? extends @Nullable Authentication> authentication,
            Predicate<Authentication> rule) {
        Authentication person = authentication.get();
        return new AuthorizationDecision(person != null && TRUST.isAuthenticated(person) && rule.test(person));
    }
}
