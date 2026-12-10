package dev.mantlekeep.portal.bff.tokenstore;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Seals a token value with AES-256-GCM: a random 96-bit nonce per value, the caller's context
 * (registration id + principal) as associated data, and the key id written into the value itself:
 * {@code v1:<key-id>:<base64url(nonce || ciphertext+tag)>}.
 */
public final class TokenCipher {

    private static final String FORMAT_VERSION = "v1";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final TokenKeyRing keyRing;
    private final SecureRandom random = new SecureRandom();

    public TokenCipher(TokenKeyRing keyRing) {
        this.keyRing = keyRing;
    }

    public String seal(String value, String context) {
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        String keyId = keyRing.activeKeyId();
        byte[] ciphertext = run(Cipher.ENCRYPT_MODE, keyRing.key(keyId).orElseThrow(), nonce, context,
                value.getBytes(StandardCharsets.UTF_8));
        byte[] body = ByteBuffer.allocate(NONCE_BYTES + ciphertext.length).put(nonce).put(ciphertext).array();
        return FORMAT_VERSION + ":" + keyId + ":" + Base64.getUrlEncoder().withoutPadding().encodeToString(body);
    }

    public String open(String sealed, String context) {
        String[] parts = sealed.split(":", 3);
        if (parts.length != 3 || !FORMAT_VERSION.equals(parts[0])) {
            throw new TokenSealException("stored token value is not sealed (" + FORMAT_VERSION + ")");
        }
        SecretKey key = keyRing.key(parts[1])
                .orElseThrow(() -> new TokenSealException("stored token names a retired or unknown key: " + parts[1]));
        byte[] body = decode(parts[2]);
        if (body.length <= NONCE_BYTES) {
            throw new TokenSealException("stored token value is truncated");
        }
        ByteBuffer buffer = ByteBuffer.wrap(body);
        byte[] nonce = new byte[NONCE_BYTES];
        buffer.get(nonce);
        byte[] ciphertext = new byte[buffer.remaining()];
        buffer.get(ciphertext);
        return new String(run(Cipher.DECRYPT_MODE, key, nonce, context, ciphertext), StandardCharsets.UTF_8);
    }

    private static byte[] run(int mode, SecretKey key, byte[] nonce, String context, byte[] input) {
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(input);
        } catch (GeneralSecurityException e) {
            throw new TokenSealException("token value failed AES-GCM (wrong key, owner or tampered)", e);
        }
    }

    private static byte[] decode(String encoded) {
        try {
            return Base64.getUrlDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw new TokenSealException("stored token value is not base64url", e);
        }
    }
}
