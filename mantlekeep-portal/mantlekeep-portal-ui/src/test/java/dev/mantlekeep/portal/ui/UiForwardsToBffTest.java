package dev.mantlekeep.portal.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The UI app and the BFF behind it, as ONE origin to the browser: {@code /api/**} and {@code /apps/**} reach the BFF (here a
 * stub on a real port), with the cookie and the status and body the BFF answered; a typed page that the BFF refuses is shown
 * as the shell's page, not JSON; a call that is not a page keeps the BFF's JSON; the UI app stays ready when the BFF is gone.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.MethodName.class)
class UiForwardsToBffTest {

    private static final HttpServer BFF = startBff();
    private static final AtomicReference<String> SAW_COOKIE = new AtomicReference<>();
    private static final HttpClient BROWSER = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    @LocalServerPort
    int port;

    @DynamicPropertySource
    static void bff(DynamicPropertyRegistry properties) {
        String upstream = "http://127.0.0.1:" + BFF.getAddress().getPort();
        properties.add("spring.cloud.gateway.server.webmvc.routes[0].id", () -> "bff-api");
        properties.add("spring.cloud.gateway.server.webmvc.routes[0].uri", () -> upstream);
        properties.add("spring.cloud.gateway.server.webmvc.routes[0].predicates[0]", () -> "Path=/api/**");
        properties.add("spring.cloud.gateway.server.webmvc.routes[1].id", () -> "bff-apps");
        properties.add("spring.cloud.gateway.server.webmvc.routes[1].uri", () -> upstream);
        properties.add("spring.cloud.gateway.server.webmvc.routes[1].predicates[0]", () -> "Path=/apps/**");
    }

    @AfterAll
    static void stopBff() {
        BFF.stop(0);
    }

    @Test
    void anApiCallReachesTheBffWithTheCookieAndItsAnswerComesBack() throws Exception {
        HttpResponse<String> answer = get("/api/shell/me", "application/json", "cobalt-session=abc");
        assertThat(answer.statusCode()).isEqualTo(200);
        assertThat(answer.body()).isEqualTo("{\"username\":\"someone\",\"contract\":1}");
        assertThat(SAW_COOKIE.get()).isEqualTo("cobalt-session=abc");
    }

    @Test
    void theBffsSessionCookieAndRedirectsPassThroughUnchanged() throws Exception {
        HttpResponse<String> login = get("/api/login?to=/x", "text/html", null);
        assertThat(login.statusCode()).isEqualTo(302);
        assertThat(login.headers().firstValue("Location")).contains("http://idp.test/auth");
        assertThat(login.headers().allValues("Set-Cookie")).containsExactly("cobalt-session=new; Path=/; HttpOnly");
    }

    @Test
    void aChildPathReachesTheBff() throws Exception {
        assertThat(get("/apps/stub/echo", "application/json", "cobalt-session=abc").statusCode()).isEqualTo(200);
    }

    @Test
    void aTypedPageTheBffRefusesAsNotSignedInSendsThePersonToSignInComingBack() throws Exception {
        HttpResponse<String> answer = get("/apps/deploys/approvals?x=1", "text/html,application/xhtml+xml", null);
        assertThat(answer.statusCode()).isEqualTo(302);
        assertThat(answer.headers().firstValue("Location").orElse(""))
                .endsWith("/api/login?to=%2Fapps%2Fdeploys%2Fapprovals%3Fx%3D1");
    }

    @Test
    void aTypedPageTheBffRefusesAsNotOpenToYouIsTheShellsPageNeverJson() throws Exception {
        HttpResponse<String> answer = get("/apps/deploys/approvals", "text/html", "cobalt-session=denied");
        assertThat(answer.statusCode()).isEqualTo(403);
        assertThat(answer.body()).contains("This is not open to you in Alpha").doesNotContain("\"error\"");
        assertThat(answer.headers().firstValue("Content-Security-Policy")).isPresent();
        assertThat(answer.headers().firstValue("Content-Type").orElse("")).startsWith("text/html");
    }

    @Test
    void aChildsOwnRefusalIsPassedOnUntouchedNeverLoopedThroughSignInNorReplacedByTheShellsPage() throws Exception {
        for (String refusal : new String[] {"401", "403"}) {
            HttpResponse<String> answer = get("/apps/child/own" + refusal, "text/html", "cobalt-session=abc");
            assertThat(answer.statusCode()).isEqualTo(Integer.parseInt(refusal));
            assertThat(answer.body()).isEqualTo("child says no");
            assertThat(answer.headers().firstValue("Location")).isEmpty();
            assertThat(answer.headers().firstValue("X-Mantle-Refusal")).isEmpty();
        }
    }

    @Test
    void aCallThatIsNotAPageKeepsTheBffsJsonRefusal() throws Exception {
        HttpResponse<String> answer = get("/apps/deploys/approvals", "application/json", "cobalt-session=denied");
        assertThat(answer.statusCode()).isEqualTo(403);
        assertThat(answer.body()).isEqualTo("{\"error\":\"forbidden\"}");
        HttpResponse<String> signedOut = get("/api/shell/me", "application/json", null);
        assertThat(signedOut.statusCode()).isEqualTo(401);
    }

    /** Last by name: it takes the BFF away. */
    @Test
    void zzTheUiAppStaysReadyAndServesTheShellWhileTheBffIsGone() throws Exception {
        BFF.stop(0);
        assertThat(get("/api/shell/me", "application/json", null).statusCode()).as("the BFF's paths fail, as a gateway's do")
                .isEqualTo(502);
        assertThat(get("/actuator/health/readiness", "application/json", null).statusCode()).isEqualTo(200);
        assertThat(get("/actuator/health/liveness", "application/json", null).statusCode()).isEqualTo(200);
        assertThat(get("/shell/portal.html", "text/html", null).statusCode()).isEqualTo(200);
        assertThat(get("/", "text/html", null).statusCode()).isEqualTo(200);
    }

    private HttpResponse<String> get(String path, String accept, String cookie) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).header("Accept", accept);
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return BROWSER.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    /** A stand-in BFF: signed out unless a cookie says otherwise; "denied" is signed in but refused. */
    private static HttpServer startBff() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            server.createContext("/", exchange -> {
                String cookie = exchange.getRequestHeaders().getFirst("Cookie");
                String path = exchange.getRequestURI().getPath();
                int status = 200;
                String body = "{}";
                if (path.equals("/api/login")) {
                    exchange.getResponseHeaders().add("Location", "http://idp.test/auth");
                    exchange.getResponseHeaders().add("Set-Cookie", "cobalt-session=new; Path=/; HttpOnly");
                    status = 302;
                } else if (path.startsWith("/apps/child/")) {
                    // a child app's OWN refusal: no portal marker
                    status = path.endsWith("401") ? 401 : 403;
                    body = "child says no";
                } else if (cookie == null) {
                    status = 401;
                    body = "{\"error\":\"unauthenticated\"}";
                    exchange.getResponseHeaders().add("X-Mantle-Refusal", "portal");
                } else if (cookie.contains("denied")) {
                    status = 403;
                    body = "{\"error\":\"forbidden\"}";
                    exchange.getResponseHeaders().add("X-Mantle-Refusal", "portal");
                } else if (path.equals("/api/shell/me")) {
                    SAW_COOKIE.set(cookie);
                    body = "{\"username\":\"someone\",\"contract\":1}";
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
