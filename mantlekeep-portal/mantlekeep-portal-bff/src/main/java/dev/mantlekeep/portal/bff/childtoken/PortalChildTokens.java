package dev.mantlekeep.portal.bff.childtoken;

import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenUnavailableException.Reason;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * The {@code portal} adapter of {@link ChildTokenIssuer}, the default: this BFF signs a short token per
 * (person, child) with its own key. {@code iss} this portal's external URL, {@code aud} the child's id alone,
 * {@code sub} and {@code preferred_username} the person, {@code groups} the person's groups, a fresh {@code jti}.
 * Kept in this replica's memory until {@code refreshAhead} before it expires; never stored, never sent to the browser.
 */
public final class PortalChildTokens implements ChildTokenIssuer {

    /** The longest a portal-issued child token may live. */
    public static final Duration MAX_LIFETIME = Duration.ofMinutes(5);

    private final URI issuer;
    private final Duration lifetime;
    private final Clock clock;
    private final String activeKeyId;
    private final JwtEncoder encoder;
    private final PersonTokenMemory<String> memory;

    public PortalChildTokens(URI issuer, PortalSigningKeys keys, Duration lifetime, Duration refreshAhead, Clock clock) {
        if (!issuer.isAbsolute() || issuer.getHost() == null) {
            throw new IllegalArgumentException("the portal's child-token issuer must be its external URL, e.g. "
                    + "https://portal.example.com: " + issuer);
        }
        if (lifetime.isNegative() || lifetime.isZero() || lifetime.compareTo(MAX_LIFETIME) > 0) {
            throw new IllegalArgumentException("a portal-issued child token lives more than 0 and at most "
                    + MAX_LIFETIME.toMinutes() + " minutes: " + lifetime);
        }
        if (refreshAhead.compareTo(lifetime) >= 0) {
            throw new IllegalArgumentException("the child-token refresh margin " + refreshAhead
                    + " must be shorter than the portal token's lifetime " + lifetime);
        }
        this.issuer = issuer;
        this.lifetime = lifetime;
        this.clock = clock;
        this.activeKeyId = keys.activeKeyId();
        this.encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(keys.signingSet()));
        this.memory = new PersonTokenMemory<>(refreshAhead, clock);
    }

    @Override
    public String accessTokenFor(ChildApp child, Authentication person) {
        if (!(person instanceof OAuth2AuthenticationToken login) || !(login.getPrincipal() instanceof OidcUser user)) {
            throw new ChildTokenUnavailableException(Reason.SIGN_IN_AGAIN, "child " + child.id() + ": the session holds no login");
        }
        String kept = memory.find(child.id(), person.getName());
        if (kept != null) {
            return kept;
        }
        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plus(lifetime);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer.toString())
                .audience(List.of(child.id()))
                .subject(user.getSubject())
                .claim("preferred_username", user.getPreferredUsername() == null ? user.getSubject() : user.getPreferredUsername())
                .claim("groups", Objects.requireNonNullElse(user.getClaimAsStringList("groups"), List.of()))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(activeKeyId).type("JWT").build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        memory.keep(child.id(), person.getName(), token, expiresAt);
        return token;
    }

    @Override
    public void forgetPerson(String principalName) {
        memory.forgetPerson(principalName);
    }
}
