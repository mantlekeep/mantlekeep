package dev.mantlekeep.portal.bff.identity;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.test.context.DynamicPropertyRegistry;

/** The real BFF on a real port against a real Postgres, as the identity-provider outage tests drive it. */
final class RunningPortal {

    private static final HttpClient BROWSER = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    private RunningPortal() {}

    /** The settings a deployment supplies; only the issuer varies between the tests. */
    static void configure(DynamicPropertyRegistry registry, String issuer) throws IOException {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        Path tokenKeys = Files.createTempFile("token-keys", "");
        Files.writeString(tokenKeys, "k1 " + Base64.getEncoder().encodeToString(key) + "\n");
        registry.add("MANTLEKEEP_BFF_DB_URL", () -> System.getenv("BFF_TEST_JDBC_URL"));
        registry.add("db-password", () -> "t");
        registry.add("oidc-client-secret", () -> "client-secret");
        registry.add("MANTLEKEEP_BFF_OIDC_ISSUER", () -> issuer);
        registry.add("MANTLEKEEP_BFF_COOKIE_SECURE", () -> "false");
        registry.add("mantlekeep.portal.token-store.key-file", tokenKeys::toString);
    }

    static HttpResponse<String> get(int port, String path) throws IOException, InterruptedException {
        return BROWSER.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .build(), HttpResponse.BodyHandlers.ofString());
    }
}
