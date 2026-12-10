package dev.mantlekeep.portal.bff.nav;

import dev.mantlekeep.portal.bff.apps.ChildApp;
import dev.mantlekeep.portal.bff.childtoken.ChildTokenIssuer;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * {@link ChildReader} over HTTP/1.1 (as the proxy speaks to children), two seconds end to end, no redirect followed.
 * A child that takes longer, answers anything but 200, or cannot be given a token is "did not answer": logged at
 * debug with the child's id and the reason, never its body.
 */
@Component
public class HttpChildReader implements ChildReader {

    static final Duration TIMEOUT = Duration.ofSeconds(2);
    private static final Logger LOG = LoggerFactory.getLogger(HttpChildReader.class);

    private final ChildTokenIssuer tokens;
    private final HttpClient http;

    public HttpChildReader(ChildTokenIssuer tokens) {
        this.tokens = tokens;
        this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER).executor(Executors.newVirtualThreadPerTaskExecutor()).build();
    }

    @Override
    public Optional<String> read(ChildApp child, String path, Authentication person) {
        try {
            String token = tokens.accessTokenFor(child, person);
            URI target = child.upstream().resolve(path);
            HttpRequest request = HttpRequest.newBuilder(target).timeout(TIMEOUT).GET()
                    .header("Accept", "application/json").header("Authorization", "Bearer " + token).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                LOG.debug("child {} {} answered {}: unknown", child.id(), path, response.statusCode());
                return Optional.empty();
            }
            return Optional.of(response.body());
        } catch (IOException | RuntimeException e) {
            LOG.debug("child {} {} not read: {}", child.id(), path, e.getClass().getSimpleName());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }
}
