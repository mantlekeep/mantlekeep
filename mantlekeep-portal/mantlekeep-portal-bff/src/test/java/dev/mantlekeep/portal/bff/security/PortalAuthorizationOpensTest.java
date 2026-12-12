package dev.mantlekeep.portal.bff.security;

import static org.assertj.core.api.Assertions.assertThat;

import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ConfiguredAppRegistry;
import dev.mantlekeep.portal.bff.portal.ChildOpens;
import dev.mantlekeep.portal.bff.portal.OpensAnswer;
import dev.mantlekeep.portal.bff.portal.PortalAccess;
import dev.mantlekeep.portal.bff.portal.PortalComponent;
import dev.mantlekeep.portal.bff.portal.PortalManifest;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/** The typed-URL check reads what the child last answered the person: its "no" is a 403 before the child is called. */
class PortalAuthorizationOpensTest {

    private final PortalAccess access = new PortalAccess(new PortalManifest("beta", "Beta", List.of("Admins"), null,
            List.of(new PortalComponent("policy", "Door policy", List.of("Admins"), null, null, null, null, null, "/api/policy/opens")),
            null, null), new ConfiguredAppRegistry(List.of(new ChildApp("policy", "Door policy", URI.create("http://127.0.0.1:1"),
            null, null, "policy"))));

    private static Authentication auditor() {
        OidcIdToken token = OidcIdToken.withTokenValue("t").claim("sub", "kate.auditor")
                .claim("preferred_username", "kate.auditor").claim("groups", List.of("Admins")).build();
        return new OAuth2AuthenticationToken(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("OIDC_USER")), token,
                "preferred_username"), List.of(), "keycloak");
    }

    private boolean allowed(ChildOpens remembered) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/apps/policy/");
        return PortalAuthorization.childPath(access, person -> remembered)
                .authorize(PortalAuthorizationOpensTest::auditor, new RequestAuthorizationContext(request)).isGranted();
    }

    @Test
    void theChildsLastNoIsARefusalAndNothingKnownLeavesItToTheGroups() {
        ChildOpens no = new ChildOpens(Map.of("policy", Optional.of(new OpensAnswer(false, Map.of(), "platform roles only"))));
        assertThat(allowed(no)).isFalse();
        assertThat(allowed(ChildOpens.EVERYTHING)).isTrue();
        assertThat(allowed(new ChildOpens(Map.of("policy", Optional.empty())))).as("silent is not a no").isTrue();
    }
}
