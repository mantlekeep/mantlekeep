package dev.mantlekeep.portal.bff.childtoken;

import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ChildTokenSettings;
import dev.mantlekeep.portal.bff.apps.TokenIssuer;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.security.core.Authentication;

/**
 * Chooses the adapter per child, by its config ({@code token.issuer}): the ONE {@link ChildTokenIssuer} the
 * proxy and sign-out see. A child whose issuer has no adapter here was refused at start, never at a request.
 */
public final class ChildTokenIssuers implements ChildTokenIssuer {

    private final Map<TokenIssuer, ChildTokenIssuer> adapters;

    public ChildTokenIssuers(Map<TokenIssuer, ChildTokenIssuer> adapters) {
        this.adapters = new EnumMap<>(adapters);
    }

    @Override
    public String accessTokenFor(ChildApp child, Authentication person) {
        TokenIssuer issuer = child.tokenSettings().map(ChildTokenSettings::issuer)
                .orElseThrow(() -> new IllegalArgumentException("child " + child.id() + " receives no token"));
        ChildTokenIssuer adapter = adapters.get(issuer);
        if (adapter == null) {
            throw new IllegalStateException("child " + child.id() + ": no " + issuer + " issuer is configured");
        }
        return adapter.accessTokenFor(child, person);
    }

    @Override
    public void forgetPerson(String principalName) {
        adapters.values().forEach(adapter -> adapter.forgetPerson(principalName));
    }
}
