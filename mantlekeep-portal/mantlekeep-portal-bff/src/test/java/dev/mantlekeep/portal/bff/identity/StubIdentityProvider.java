package dev.mantlekeep.portal.bff.identity;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.locks.LockSupport;

/**
 * A stand-in for Keycloak's discovery endpoint. The port is reserved at construction so a context can name the issuer
 * while the stub is still stopped; {@link #start()} then brings the "Keycloak" up on that address.
 */
final class StubIdentityProvider implements AutoCloseable {

    private final int port;
    private final String issuerClaim;
    private HttpServer server;
    private ServerSocket hanging;

    /** @param issuerClaim what the discovery document's {@code issuer} says; null: the address it is served at */
    StubIdentityProvider(String issuerClaim) {
        try (ServerSocket reserved = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            this.port = reserved.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        this.issuerClaim = issuerClaim == null ? issuer() : issuerClaim;
    }

    String issuer() {
        return "http://127.0.0.1:" + port + "/realms/mantle";
    }

    String authorizationEndpoint() {
        return issuer() + "/protocol/openid-connect/auth";
    }

    /** Accepts connections and never answers, as a Keycloak whose database is down or a half-open load balancer does. */
    void hangUntilStarted() throws IOException {
        hanging = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
        Thread.ofVirtual().start(() -> {
            try {
                while (true) {
                    hanging.accept();
                }
            } catch (IOException closed) {
                // start() or close() ends the hanging
            }
        });
    }

    void start() throws IOException {
        if (hanging != null) {
            hanging.close();
        }
        server = bindWhenFree();
        server.createContext("/realms/mantle/.well-known/openid-configuration", exchange -> {
            byte[] body = discoveryDocument().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    /**
     * The hanging socket's close is finished by its accepting thread, so the port can still be held for a moment after
     * {@code close()} returns: retried for up to two seconds rather than failing on the race.
     */
    private HttpServer bindWhenFree() throws IOException {
        long deadline = System.nanoTime() + Duration.ofSeconds(2).toNanos();
        while (true) {
            try {
                return HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
            } catch (BindException stillHeld) {
                if (System.nanoTime() > deadline) {
                    throw stillHeld;
                }
                LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
            }
        }
    }

    private String discoveryDocument() {
        String protocol = issuer() + "/protocol/openid-connect";
        return """
                {"issuer":"%s","authorization_endpoint":"%s/auth","token_endpoint":"%s/token",
                 "jwks_uri":"%s/certs","userinfo_endpoint":"%s/userinfo","end_session_endpoint":"%s/logout",
                 "response_types_supported":["code"],"subject_types_supported":["public"],
                 "id_token_signing_alg_values_supported":["RS256"]}
                """.formatted(issuerClaim, protocol, protocol, protocol, protocol, protocol);
    }

    @Override
    public void close() {
        try {
            if (hanging != null) {
                hanging.close();
            }
        } catch (IOException alreadyClosed) {
            // nothing to release
        }
        if (server != null) {
            server.stop(0);
        }
    }
}
