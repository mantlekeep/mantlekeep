package dev.mantlekeep.portal.bff.proxy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.http.client.autoconfigure.imperative.ImperativeHttpClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;

/**
 * The proxy's client speaks plain HTTP/1.1 to a child: the JDK client's default asks a plain-http server to
 * upgrade to h2c, and a Node.js child (Next.js) drops the connection on that, so the BFF answered 502.
 */
class ChildHttpVersionTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withPropertyValues("spring.http.clients.imperative.factory=jdk")
            .withConfiguration(AutoConfigurations.of(
                    HttpClientAutoConfiguration.class, ImperativeHttpClientAutoConfiguration.class))
            .withUserConfiguration(ChildHttpClientConfiguration.class);

    @Test
    void aChildIsAskedNothingButHttp11() throws Exception {
        try (ServerSocket child = new ServerSocket(0)) {
            CompletableFuture<List<String>> received = CompletableFuture.supplyAsync(() -> answerOnce(child));

            context.run(beans -> {
                ClientHttpRequestFactory requests = beans.getBean(ClientHttpRequestFactory.class);
                URI uri = URI.create("http://127.0.0.1:" + child.getLocalPort() + "/apps/nextjs-starter/");
                try (ClientHttpResponse response = requests.createRequest(uri, HttpMethod.GET).execute()) {
                    assertThat(response.getStatusCode().value()).isEqualTo(200);
                }
            });

            assertThat(received.get()).first().asString().endsWith("HTTP/1.1");
            assertThat(received.get()).noneMatch(line -> line.toLowerCase().startsWith("upgrade:"))
                    .noneMatch(line -> line.toLowerCase().startsWith("http2-settings:"));
        }
    }

    // Reads one request head, answers 200, returns the head's lines.
    private static List<String> answerOnce(ServerSocket server) {
        try (Socket socket = server.accept()) {
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            List<String> head = new ArrayList<>();
            for (String line = in.readLine(); line != null && !line.isEmpty(); line = in.readLine()) {
                head.add(line);
            }
            OutputStream out = socket.getOutputStream();
            out.write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            out.flush();
            return head;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
