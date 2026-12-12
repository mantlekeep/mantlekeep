package dev.mantlekeep.portal.bff.tokenstore;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/**
 * The AES-256 keys that seal login tokens at rest. {@code activeKeyId} seals new values; every key
 * opens values that name it, so rotation = add a key first in the file, retire the old one later.
 */
public record TokenKeyRing(String activeKeyId, Map<String, SecretKey> keys) {

    private static final Pattern KEY_ID = Pattern.compile("[A-Za-z0-9_-]{1,32}");
    private static final int KEY_BYTES = 32;

    public TokenKeyRing {
        keys = Map.copyOf(keys);
        if (activeKeyId == null || !keys.containsKey(activeKeyId)) {
            throw new IllegalArgumentException("the active key id names no key in the ring: " + activeKeyId);
        }
    }

    public Optional<SecretKey> key(String keyId) {
        return Optional.ofNullable(keys.get(keyId));
    }

    /** Reads a key file: one {@code <key-id> <base64 32-byte key>} per line, the first is active. */
    public static TokenKeyRing fromFile(Path keyFile) {
        Map<String, SecretKey> keys = new LinkedHashMap<>();
        for (String line : readLines(keyFile)) {
            String trimmed = line.strip();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            String[] fields = trimmed.split("\\s+");
            if (fields.length != 2 || !KEY_ID.matcher(fields[0]).matches()) {
                throw new IllegalArgumentException("token key file: expected '<key-id> <base64 key>' per line");
            }
            keys.put(fields[0], aesKey(fields[0], fields[1]));
        }
        if (keys.isEmpty()) {
            throw new IllegalArgumentException("token key file holds no key: " + keyFile);
        }
        return new TokenKeyRing(keys.keySet().iterator().next(), keys);
    }

    private static SecretKey aesKey(String keyId, String encoded) {
        byte[] key = Base64.getDecoder().decode(encoded);
        if (key.length != KEY_BYTES) {
            throw new IllegalArgumentException("token key " + keyId + " is not 32 bytes (AES-256)");
        }
        return new SecretKeySpec(key, "AES");
    }

    private static Iterable<String> readLines(Path keyFile) {
        try {
            return Files.readAllLines(keyFile);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the token key file " + keyFile, e);
        }
    }
}
