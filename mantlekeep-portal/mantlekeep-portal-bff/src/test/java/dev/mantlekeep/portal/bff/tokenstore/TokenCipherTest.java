package dev.mantlekeep.portal.bff.tokenstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class TokenCipherTest {

    private static final String TOKEN = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJrZWx2aW4ifQ.c2lnbmF0dXJl";
    private static final String CONTEXT = "keycloak|kate";

    @Test
    void sealedValueHoldsNoReadableTokenAndOpensBack() {
        TokenCipher cipher = new TokenCipher(KeyRings.of("k1"));

        String sealed = cipher.seal(TOKEN, CONTEXT);

        assertThat(sealed).startsWith("v1:k1:").doesNotContain("eyJ").doesNotContain("kate");
        assertThat(cipher.open(sealed, CONTEXT)).isEqualTo(TOKEN);
    }

    @Test
    void eachSealUsesAFreshNonce() {
        TokenCipher cipher = new TokenCipher(KeyRings.of("k1"));

        assertThat(cipher.seal(TOKEN, CONTEXT)).isNotEqualTo(cipher.seal(TOKEN, CONTEXT));
    }

    @Test
    void aValueMovedToAnotherPrincipalDoesNotOpen() {
        TokenCipher cipher = new TokenCipher(KeyRings.of("k1"));
        String sealed = cipher.seal(TOKEN, CONTEXT);

        assertThatThrownBy(() -> cipher.open(sealed, "keycloak|attacker"))
                .isInstanceOf(TokenSealException.class);
    }

    @Test
    void aTamperedValueDoesNotOpen() {
        TokenCipher cipher = new TokenCipher(KeyRings.of("k1"));
        String sealed = cipher.seal(TOKEN, CONTEXT);
        byte[] body = Base64.getUrlDecoder().decode(sealed.substring("v1:k1:".length()));
        body[body.length - 1] ^= 1;
        String tampered = "v1:k1:" + Base64.getUrlEncoder().withoutPadding().encodeToString(body);

        assertThatThrownBy(() -> cipher.open(tampered, CONTEXT)).isInstanceOf(TokenSealException.class);
    }

    @Test
    void afterRotationOldValuesStillOpenAndNewOnesUseTheNewKey() {
        TokenKeyRing before = KeyRings.of("k1");
        String sealedUnderOldKey = new TokenCipher(before).seal(TOKEN, CONTEXT);
        TokenCipher rotated = new TokenCipher(KeyRings.rotated(before, "k2"));

        assertThat(rotated.open(sealedUnderOldKey, CONTEXT)).isEqualTo(TOKEN);
        assertThat(rotated.seal(TOKEN, CONTEXT)).startsWith("v1:k2:");
    }

    @Test
    void aValueUnderARetiredKeyIsRefusedByName() {
        String sealed = new TokenCipher(KeyRings.of("k1")).seal(TOKEN, CONTEXT);
        TokenCipher withoutK1 = new TokenCipher(KeyRings.of("k2"));

        assertThatThrownBy(() -> withoutK1.open(sealed, CONTEXT))
                .isInstanceOf(TokenSealException.class).hasMessageContaining("k1");
    }

    @Test
    void aPlainTextValueIsRefusedNotPassedThrough() {
        TokenCipher cipher = new TokenCipher(KeyRings.of("k1"));

        assertThatThrownBy(() -> cipher.open(TOKEN, CONTEXT)).isInstanceOf(TokenSealException.class);
    }
}
