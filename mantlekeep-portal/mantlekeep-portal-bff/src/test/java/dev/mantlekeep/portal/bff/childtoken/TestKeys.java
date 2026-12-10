package dev.mantlekeep.portal.bff.childtoken;

import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/** Two RSA keys as PKCS#8 PEM blocks, made fresh for each test run: no key material is committed. */
final class TestKeys {

    static final String FIRST = pem();
    static final String SECOND = pem();

    private TestKeys() {}

    private static String pem() {
        try {
            KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
            rsa.initialize(2048);
            String body = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(rsa.generateKeyPair().getPrivate().getEncoded());
            return "-----BEGIN PRIVATE KEY-----\n" + body + "\n-----END PRIVATE KEY-----\n";
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
