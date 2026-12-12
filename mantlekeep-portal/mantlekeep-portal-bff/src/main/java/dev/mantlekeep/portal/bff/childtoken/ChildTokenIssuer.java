package dev.mantlekeep.portal.bff.childtoken;

import dev.mantlekeep.portal.bff.apps.ChildApp;
import org.springframework.security.core.Authentication;

/**
 * The PORT a child's token comes through. The BFF always decides which
 * child gets which token; an adapter only issues it. Adapters: {@link PortalChildTokens} (the BFF signs, the
 * default) and {@link ChildTokenExchange} (Keycloak exchanges). Never the login token, never stored at rest,
 * never sent to the browser.
 */
public interface ChildTokenIssuer {

    /** The bearer value for {@code child}, acting as {@code person}; throws rather than return a wrong one. */
    String accessTokenFor(ChildApp child, Authentication person);

    /** Ends every child token this replica holds for the person (their sign-out). */
    void forgetPerson(String principalName);
}
