package dev.mantlekeep.portal.bff.childtoken;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The keys this portal signs child tokens with, from ONE mounted file (a Secret): one or more PKCS#8 RSA
 * {@code PRIVATE KEY} PEM blocks. The FIRST signs; every key is published in the JWKS, so a key moved down
 * the file keeps verifying the tokens it signed until they expire. Each key's id is its RFC 7638 thumbprint,
 * so the file names nothing and two replicas reading it always agree.
 *
 * <p>RS256, not ES256: every verifier a child configures (the TS and Python child SDKs, a
 * Java child's verifier, the child-bearer conformance suite) accepts RS256 and nothing else, so a portal token is
 * verified by configuration alone, with no SDK change.
 */
public final class PortalSigningKeys {

    private static final Pattern PEM_BLOCK = Pattern.compile(
            "-----BEGIN PRIVATE KEY-----([A-Za-z0-9+/=\\s]+)-----END PRIVATE KEY-----");
    private static final int MIN_RSA_BITS = 2048;

    private final JWKSet keys;

    private PortalSigningKeys(List<JWK> keys) {
        this.keys = new JWKSet(keys);
    }

    /** No key: this portal issues no token itself and publishes an empty key set. */
    public static PortalSigningKeys none() {
        return new PortalSigningKeys(List.of());
    }

    public boolean isEmpty() {
        return keys.getKeys().isEmpty();
    }

    /** Reads the key file; refuses one that holds no usable key, a key under 2048 bits, or the same key twice. */
    public static PortalSigningKeys fromFile(Path file) {
        String pem;
        try {
            pem = Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException("the portal's child-token signing key file does not open: " + file, e);
        }
        List<JWK> keys = new ArrayList<>();
        Matcher block = PEM_BLOCK.matcher(pem);
        while (block.find()) {
            RSAKey key = rsaKey(block.group(1));
            if (keys.stream().anyMatch(known -> known.getKeyID().equals(key.getKeyID()))) {
                throw new IllegalStateException("the portal's child-token signing key file " + file + " holds one key twice");
            }
            keys.add(key);
        }
        if (keys.isEmpty()) {
            throw new IllegalStateException("the portal's child-token signing key file " + file
                    + " holds no PKCS#8 RSA PRIVATE KEY (openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048)");
        }
        return new PortalSigningKeys(keys);
    }

    /** Every key, private parts included: the encoder's source. Never published. */
    JWKSet signingSet() {
        return keys;
    }

    /** The id of the key that signs new tokens: the file's first. */
    String activeKeyId() {
        return keys.getKeys().getFirst().getKeyID();
    }

    /** The JWKS a child fetches: public parts only, every key in the file. */
    public Map<String, Object> publicJwks() {
        return keys.toPublicJWKSet().toJSONObject();
    }

    private static RSAKey rsaKey(String base64) {
        try {
            KeyFactory rsa = KeyFactory.getInstance("RSA");
            byte[] der = Base64.getMimeDecoder().decode(base64);
            if (!(rsa.generatePrivate(new PKCS8EncodedKeySpec(der)) instanceof RSAPrivateCrtKey privateKey)) {
                throw new IllegalStateException("a child-token signing key must be an RSA key with its CRT parameters");
            }
            if (privateKey.getModulus().bitLength() < MIN_RSA_BITS) {
                throw new IllegalStateException("a child-token signing key must be at least " + MIN_RSA_BITS + " bits");
            }
            RSAPublicKey publicKey = (RSAPublicKey) rsa.generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            return new RSAKey.Builder(publicKey).privateKey(privateKey).keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256).keyIDFromThumbprint().build();
        } catch (GeneralSecurityException | JOSEException | IllegalArgumentException e) {
            throw new IllegalStateException("a child-token signing key is not a PKCS#8 RSA private key", e);
        }
    }
}
