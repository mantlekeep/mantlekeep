package dev.mantlekeep.portal.bff.childtoken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.SignedJWT;
import dev.mantlekeep.portal.bff.MovableClock;
import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.apps.ChildTokenSettings;
import dev.mantlekeep.portal.bff.apps.TokenIssuer;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenUnavailableException.Reason;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

/** The portal issuer: one short RS256 token per (person, child), its audience that child alone, verifiable by its JWKS. */
class PortalChildTokensTest {

    private static final URI ISSUER = URI.create("https://beta.portal.example");
    private static final ChildApp RISK = portalChild("risk");
    private static final ChildApp LEDGER = portalChild("ledger");

    @TempDir
    Path keys;

    private final MovableClock clock = new MovableClock(Instant.parse("2026-10-24T09:00:00Z"));

    @Test
    void theTokenNamesThePersonTheirGroupsAndThisChildAloneAndVerifiesAgainstThePublishedKeys() throws Exception {
        PortalSigningKeys signing = PortalSigningKeys.fromFile(keyFile(TestKeys.FIRST));
        PortalChildTokens tokens = issuer(signing);

        SignedJWT token = SignedJWT.parse(tokens.accessTokenFor(RISK, person("kate", "Admins", "L0-SuperAdmin")));

        assertThat(token.getHeader().getAlgorithm().getName()).isEqualTo("RS256");
        assertThat(token.getHeader().getKeyID()).isEqualTo(signing.activeKeyId());
        RSAKey published = (RSAKey) JWKSet.parse(signing.publicJwks()).getKeyByKeyId(token.getHeader().getKeyID());
        assertThat(published.isPrivate()).as("the JWKS holds public keys only").isFalse();
        assertThat(token.verify(new RSASSAVerifier(published))).isTrue();
        var claims = token.getJWTClaimsSet();
        assertThat(claims.getIssuer()).isEqualTo("https://beta.portal.example");
        assertThat(claims.getAudience()).as("exactly one audience: the child's id").containsExactly("risk");
        assertThat(claims.getSubject()).isEqualTo("sub-kate");
        assertThat(claims.getStringClaim("preferred_username")).isEqualTo("kate");
        assertThat(claims.getStringListClaim("groups")).containsExactly("Admins", "L0-SuperAdmin");
        assertThat(claims.getJWTID()).isNotBlank();
        assertThat(Duration.between(claims.getIssueTime().toInstant(), claims.getExpirationTime().toInstant()))
                .isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void aTokenIsServedFromMemoryPerPersonAndChildUntilShortlyBeforeItExpires() throws Exception {
        PortalChildTokens tokens = issuer(PortalSigningKeys.fromFile(keyFile(TestKeys.FIRST)));
        OAuth2AuthenticationToken kate = person("kate", "Admins");

        String first = tokens.accessTokenFor(RISK, kate);
        assertThat(tokens.accessTokenFor(RISK, kate)).isEqualTo(first);
        assertThat(tokens.accessTokenFor(LEDGER, kate)).as("each child its own token").isNotEqualTo(first);
        assertThat(tokens.accessTokenFor(RISK, person("stella", "Users"))).as("each person their own").isNotEqualTo(first);

        clock.advance(Duration.ofMinutes(4).plusSeconds(30)); // 30 s before expiry: the refresh margin
        assertThat(tokens.accessTokenFor(RISK, kate)).as("never a token about to lapse").isNotEqualTo(first);
    }

    @Test
    void signingOutForgetsThePersonsTokens() throws Exception {
        PortalChildTokens tokens = issuer(PortalSigningKeys.fromFile(keyFile(TestKeys.FIRST)));
        OAuth2AuthenticationToken kate = person("kate", "Admins");
        String first = tokens.accessTokenFor(RISK, kate);

        tokens.forgetPerson("kate");

        assertThat(tokens.accessTokenFor(RISK, kate)).isNotEqualTo(first);
    }

    @Test
    void onRotationTheFirstKeySignsAndTheOldOneIsStillPublished() throws Exception {
        PortalSigningKeys before = PortalSigningKeys.fromFile(keyFile(TestKeys.FIRST));
        PortalSigningKeys rotated = PortalSigningKeys.fromFile(keyFile(TestKeys.SECOND + TestKeys.FIRST));

        String signedBefore = issuer(before).accessTokenFor(RISK, person("kate"));
        String signedAfter = issuer(rotated).accessTokenFor(RISK, person("kate"));

        assertThat(rotated.activeKeyId()).isNotEqualTo(before.activeKeyId());
        assertThat(JWSObject.parse(signedAfter).getHeader().getKeyID()).isEqualTo(rotated.activeKeyId());
        JWKSet published = JWKSet.parse(rotated.publicJwks());
        String oldKid = JWSObject.parse(signedBefore).getHeader().getKeyID();
        assertThat(JWSObject.parse(signedBefore).verify(new RSASSAVerifier((RSAKey) published.getKeyByKeyId(oldKid))))
                .as("a token signed before the rotation still verifies").isTrue();
    }

    @Test
    void aSessionWithoutALoginGetsNoTokenAndMustSignInAgain() throws Exception {
        PortalChildTokens tokens = issuer(PortalSigningKeys.fromFile(keyFile(TestKeys.FIRST)));

        assertThatThrownBy(() -> tokens.accessTokenFor(RISK, new TestingAuthenticationToken("kate", "n/a")))
                .isInstanceOfSatisfying(ChildTokenUnavailableException.class,
                        refused -> assertThat(refused.reason()).isEqualTo(Reason.SIGN_IN_AGAIN));
    }

    @Test
    void aLifetimeOverFiveMinutesOrARelativeIssuerIsRefusedAtStart() throws Exception {
        PortalSigningKeys signing = PortalSigningKeys.fromFile(keyFile(TestKeys.FIRST));

        assertThatThrownBy(() -> new PortalChildTokens(ISSUER, signing, Duration.ofMinutes(6), Duration.ofSeconds(30), clock))
                .hasMessageContaining("at most 5 minutes");
        assertThatThrownBy(() -> new PortalChildTokens(URI.create("/beta"), signing, Duration.ofMinutes(5),
                Duration.ofSeconds(30), clock)).hasMessageContaining("external URL");
    }

    @Test
    void aKeyFileWithoutAKeyIsRefused() throws Exception {
        assertThatThrownBy(() -> PortalSigningKeys.fromFile(keyFile("not a key\n")))
                .hasMessageContaining("holds no PKCS#8 RSA PRIVATE KEY");
        assertThatThrownBy(() -> PortalSigningKeys.fromFile(keyFile(TestKeys.FIRST + TestKeys.FIRST)))
                .hasMessageContaining("one key twice");
    }

    private PortalChildTokens issuer(PortalSigningKeys signing) {
        return new PortalChildTokens(ISSUER, signing, Duration.ofMinutes(5), Duration.ofSeconds(30), clock);
    }

    private Path keyFile(String pem) throws Exception {
        Path file = Files.createTempFile(keys, "keys", ".pem");
        Files.writeString(file, pem);
        return file;
    }

    private static ChildApp portalChild(String id) {
        return new ChildApp(id, id, URI.create("http://127.0.0.1:1"), new ChildTokenSettings(null, null, TokenIssuer.PORTAL),
                null, null);
    }

    static OAuth2AuthenticationToken person(String username, String... groups) {
        Instant now = Instant.now();
        OidcIdToken idToken = new OidcIdToken("id-token", now, now.plusSeconds(300), Map.of(
                "sub", "sub-" + username, "preferred_username", username, "groups", List.of(groups)));
        DefaultOidcUser user = new DefaultOidcUser(AuthorityUtils.NO_AUTHORITIES, idToken, "preferred_username");
        return new OAuth2AuthenticationToken(user, AuthorityUtils.NO_AUTHORITIES, "keycloak");
    }
}
