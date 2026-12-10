package dev.mantlekeep.portal.bff.tokenstore;

import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** Key rings for tests: fresh random 256-bit keys, never a fixed key in the source. */
final class KeyRings {

    private static final SecureRandom RANDOM = new SecureRandom();

    private KeyRings() {}

    static TokenKeyRing of(String keyId) {
        return new TokenKeyRing(keyId, Map.of(keyId, randomKey()));
    }

    static TokenKeyRing rotated(TokenKeyRing current, String newKeyId) {
        Map<String, SecretKey> keys = new LinkedHashMap<>(current.keys());
        keys.put(newKeyId, randomKey());
        return new TokenKeyRing(newKeyId, keys);
    }

    static SecretKey randomKey() {
        byte[] key = new byte[32];
        RANDOM.nextBytes(key);
        return new SecretKeySpec(key, "AES");
    }
}
