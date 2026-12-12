package dev.mantlekeep.portal.bff.apps;

import org.jspecify.annotations.Nullable;

/**
 * The token a child receives, and who issues it ({@link TokenIssuer}, default PORTAL).
 * PORTAL: the BFF signs a token whose audience is the child's id, so {@code audience} may be left out (it is
 * set from the id) and {@code scope} is not used. KEYCLOAK_EXCHANGE: the person's login token exchanged
 * (RFC 8693) for one whose audience is {@code audience} only, the Keycloak client the child verifies;
 * {@code scope} names the Keycloak client scope that carries that audience, by default the audience itself.
 */
public record ChildTokenSettings(@Nullable String audience, @Nullable String scope, @Nullable TokenIssuer issuer) {

    public ChildTokenSettings {
        issuer = issuer == null ? TokenIssuer.PORTAL : issuer;
        audience = audience == null || audience.isBlank() ? null : audience.strip();
        if (issuer == TokenIssuer.KEYCLOAK_EXCHANGE && audience == null) {
            throw new IllegalArgumentException("a child's Keycloak-exchanged token needs the audience the child verifies");
        }
        scope = scope == null || scope.isBlank() ? audience : scope.strip();
    }

    /** The settings for child {@code childId}: a portal-issued token's audience is the child's id and nothing else. */
    ChildTokenSettings forChild(String childId) {
        if (issuer != TokenIssuer.PORTAL) {
            return this;
        }
        if (audience != null && !audience.equals(childId)) {
            throw new IllegalArgumentException("child " + childId + ": a portal-issued token's audience is the child's id, not "
                    + audience + " (leave token.audience out, or use token.issuer: keycloak-exchange)");
        }
        return new ChildTokenSettings(childId, null, TokenIssuer.PORTAL);
    }
}
