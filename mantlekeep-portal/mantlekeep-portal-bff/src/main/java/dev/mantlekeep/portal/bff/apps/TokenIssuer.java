package dev.mantlekeep.portal.bff.apps;

/**
 * Who issues the token a child receives (config {@code token.issuer}). PORTAL, the default: this BFF signs it
 * with its own key, so onboarding a child needs no Keycloak client. KEYCLOAK_EXCHANGE: Keycloak exchanges the
 * person's login token for the child's audience (RFC 8693), for a child that trusts Keycloak only (the team directory).
 */
public enum TokenIssuer {
    PORTAL,
    KEYCLOAK_EXCHANGE
}
