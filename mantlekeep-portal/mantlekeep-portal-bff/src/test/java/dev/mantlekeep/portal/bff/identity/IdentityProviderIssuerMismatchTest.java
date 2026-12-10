package dev.mantlekeep.portal.bff.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** A Keycloak that answers with a different issuer is a loud not-ready, never a crash and never a login. */
@EnabledIfEnvironmentVariable(named = "BFF_TEST_JDBC_URL", matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IdentityProviderIssuerMismatchTest {

    private static final StubIdentityProvider KEYCLOAK = new StubIdentityProvider("http://elsewhere.example/realms/other");

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) throws IOException {
        KEYCLOAK.start();
        RunningPortal.configure(registry, KEYCLOAK.issuer());
    }

    @LocalServerPort
    int port;

    @AfterAll
    static void stopKeycloak() {
        KEYCLOAK.close();
    }

    @Test
    void aMismatchedIssuerIsNotReadyWithItsReasonAndRefusesPeople() throws Exception {
        assertThat(RunningPortal.get(port, "/actuator/health/liveness").statusCode()).isEqualTo(200);

        var readiness = RunningPortal.get(port, "/actuator/health/readiness");
        assertThat(readiness.statusCode()).isEqualTo(503);
        assertThat(readiness.body()).contains(KEYCLOAK.issuer()).contains("did not match");

        assertThat(RunningPortal.get(port, "/").statusCode()).isEqualTo(503);
    }
}
