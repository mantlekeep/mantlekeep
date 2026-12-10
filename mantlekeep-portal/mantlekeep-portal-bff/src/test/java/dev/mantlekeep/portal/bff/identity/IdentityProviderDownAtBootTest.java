package dev.mantlekeep.portal.bff.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The IdP outage, against the whole BFF: Keycloak is down while the portal starts. The portal starts,
 * says it is not ready, refuses every person-needing request, then recovers by itself when Keycloak appears.
 */
@EnabledIfEnvironmentVariable(named = "BFF_TEST_JDBC_URL", matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IdentityProviderDownAtBootTest {

    /** Where the shell sends a signed-out person, and where that sends the browser on to Keycloak (SignInController). */
    private static final String SIGN_IN = "/api/login?to=/";
    private static final String SIGN_IN_START = "/api/oauth2/authorization/keycloak";

    private static final StubIdentityProvider KEYCLOAK = new StubIdentityProvider(null);

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) throws IOException {
        RunningPortal.configure(registry, KEYCLOAK.issuer());
    }

    @LocalServerPort
    int port;

    @AfterAll
    static void stopKeycloak() {
        KEYCLOAK.close();
    }

    @Test
    void startsWithoutKeycloakRefusesPeopleAndRecoversByItself() throws Exception {
        assertThat(RunningPortal.get(port, "/actuator/health/liveness").statusCode()).isEqualTo(200);

        var readiness = RunningPortal.get(port, "/actuator/health/readiness");
        assertThat(readiness.statusCode()).isEqualTo(503);
        assertThat(readiness.body()).contains(KEYCLOAK.issuer());

        var shellPage = RunningPortal.get(port, "/");
        assertThat(shellPage.statusCode()).isEqualTo(503);
        assertThat(shellPage.body()).contains("identity provider unavailable").doesNotContain("<html");
        assertThat(shellPage.headers().firstValue("Retry-After")).isPresent();

        var protectedApi = RunningPortal.get(port, "/api/shell/nav");
        assertThat(protectedApi.statusCode()).isEqualTo(503);
        assertThat(protectedApi.headers().firstValue("Retry-After")).isPresent();

        for (String signIn : new String[] {SIGN_IN, SIGN_IN_START}) {
            var refused = RunningPortal.get(port, signIn);
            assertThat(refused.statusCode()).as(signIn).isEqualTo(503);
            assertThat(refused.headers().firstValue("Retry-After")).as(signIn).isPresent();
        }

        KEYCLOAK.start();

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(RunningPortal.get(port, "/actuator/health/readiness").statusCode()).isEqualTo(200));
        var signIn = RunningPortal.get(port, SIGN_IN);
        assertThat(signIn.statusCode()).isEqualTo(302);
        assertThat(signIn.headers().firstValue("Location")).hasValue(SIGN_IN_START);
        var login = RunningPortal.get(port, SIGN_IN_START);
        assertThat(login.statusCode()).isEqualTo(302);
        assertThat(login.headers().firstValue("Location").orElse("")).startsWith(KEYCLOAK.authorizationEndpoint());
        assertThat(RunningPortal.get(port, "/actuator/health/liveness").statusCode()).isEqualTo(200);
    }
}
