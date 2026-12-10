package dev.mantlekeep.portal.bff.childtoken;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Keycloak's token endpoint, as far as the BFF uses it: token exchange (an audience it does not know is
 * refused as Keycloak refuses it) and refresh. Records every form it receives, so a test can see exactly
 * what the BFF asked for.
 */
final class FakeTokenEndpoint implements AutoCloseable {

    static final String TOKEN_EXCHANGE = "urn:ietf:params:oauth:grant-type:token-exchange";
    static final String UNKNOWN_AUDIENCE = "portal-child-unknown";

    private final HttpServer server;
    private final List<Map<String, String>> forms = new CopyOnWriteArrayList<>();
    private final AtomicInteger issued = new AtomicInteger();

    FakeTokenEndpoint() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", this::answer);
        server.start();
    }

    String tokenUri() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/token";
    }

    List<Map<String, String>> forms() {
        return List.copyOf(forms);
    }

    List<Map<String, String>> exchanges() {
        return forms.stream().filter(form -> TOKEN_EXCHANGE.equals(form.get("grant_type"))).toList();
    }

    private void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            Map<String, String> form = decode(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            forms.add(form);
            int number = issued.incrementAndGet();
            String grant = form.get("grant_type");
            if (TOKEN_EXCHANGE.equals(grant) && UNKNOWN_AUDIENCE.equals(form.get("audience"))) {
                send(exchange, 400, "{\"error\":\"invalid_client\",\"error_description\":\"Audience not found\"}");
            } else if (TOKEN_EXCHANGE.equals(grant)) {
                send(exchange, 200, "{\"access_token\":\"exchanged-" + form.get("audience") + "-" + number
                        + "\",\"token_type\":\"Bearer\",\"expires_in\":300,"
                        + "\"issued_token_type\":\"urn:ietf:params:oauth:token-type:access_token\"}");
            } else if ("refresh_token".equals(grant)) {
                send(exchange, 200, "{\"access_token\":\"login-refreshed-" + number + "\",\"token_type\":\"Bearer\","
                        + "\"expires_in\":300,\"refresh_token\":\"refresh-" + number + "\"}");
            } else {
                send(exchange, 400, "{\"error\":\"unsupported_grant_type\"}");
            }
        }
    }

    private static void send(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private static Map<String, String> decode(String form) {
        return Arrays.stream(form.split("&")).map(pair -> pair.split("=", 2))
                .collect(Collectors.toMap(pair -> URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                        pair -> pair.length > 1 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : ""));
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
