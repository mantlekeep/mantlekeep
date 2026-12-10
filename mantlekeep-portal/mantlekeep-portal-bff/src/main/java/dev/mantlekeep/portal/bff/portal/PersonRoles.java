package dev.mantlekeep.portal.bff.portal;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/**
 * What the portal's role rules match for a person, from the verified ID token: their coarse groups
 * ({@code groups}: Users, Admins) and their realm roles ({@code roles}, e.g. release-approver), so a view
 * can follow a role a person holds without making it a group. Nothing if not signed in.
 */
public final class PersonRoles {

    private PersonRoles() {}

    public static Set<String> of(@Nullable Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof OidcUser person)) {
            return Set.of();
        }
        Set<String> held = new LinkedHashSet<>(claim(person, "groups"));
        held.addAll(claim(person, "roles"));
        return Set.copyOf(held);
    }

    private static List<String> claim(OidcUser person, String name) {
        List<String> values = person.getClaimAsStringList(name);
        return values == null ? List.of() : values;
    }
}
