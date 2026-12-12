package dev.mantlekeep.portal.bff.secrets;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.ConfigTreePropertySource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * A secret reaches the BFF only from a mounted file. Every other way Spring would take one, an
 * environment variable under any of its relaxed names, a system property, a command-line argument, the deployment's
 * portal.yaml or a JDBC URL with a password, refuses the start, naming the key and its source.
 */
class SecretsFromMountedFilesTest {

    @TempDir
    Path secrets;

    private final SecretsFromMountedFiles guard = new SecretsFromMountedFiles();

    @Test
    void secretsInTheMountedDirectoryStart() throws IOException {
        StandardEnvironment environment = environmentWithMountedSecrets();
        environment.getPropertySources().addLast(packagedConfig());
        assertThatCode(() -> guard.postProcessEnvironment(environment, null)).doesNotThrowAnyException();
    }

    @Test
    void aSecretInAnEnvironmentVariableIsRefusedUnderEveryRelaxedName() throws IOException {
        for (String variable : new String[] {"DB_PASSWORD", "OIDC_CLIENT_SECRET", "SPRING_DATASOURCE_PASSWORD",
                "SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_KEYCLOAK_CLIENT_SECRET"}) {
            StandardEnvironment environment = environmentWithMountedSecrets();
            environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource(
                    StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, Map.of(variable, "leaked")));
            assertThatThrownBy(() -> guard.postProcessEnvironment(environment, null)).as(variable)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("from " + StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        }
    }

    @Test
    void aSecretOnTheCommandLineOrInThePortalsOwnConfigFileIsRefused() throws IOException {
        for (String source : new String[] {"commandLineArgs", "Config resource 'file [/etc/portal-bff/portal.yaml]'"}) {
            StandardEnvironment environment = environmentWithMountedSecrets();
            environment.getPropertySources().addFirst(new MapPropertySource(source,
                    Map.of("spring.datasource.password", "leaked")));
            assertThatThrownBy(() -> guard.postProcessEnvironment(environment, null)).as(source)
                    .hasMessageContaining("spring.datasource.password (from " + source + ")");
        }
    }

    @Test
    void aJdbcUrlCarryingAPasswordIsRefused() throws IOException {
        StandardEnvironment environment = environmentWithMountedSecrets();
        environment.getPropertySources().addFirst(new MapPropertySource("env-like",
                Map.of("MANTLEKEEP_BFF_DB_URL", "jdbc:postgresql://db/portal?user=portal_service&Password=leaked")));
        assertThatThrownBy(() -> guard.postProcessEnvironment(environment, null))
                .hasMessageContaining("MANTLEKEEP_BFF_DB_URL carries a password= of its own");
    }

    @Test
    void anUnsetDatabaseUrlIsLeftToTheStartToRefuseOnItsOwn() throws IOException {
        StandardEnvironment environment = environmentWithMountedSecrets();
        environment.getPropertySources().addLast(packagedConfig());
        assertThatCode(() -> guard.postProcessEnvironment(environment, null)).doesNotThrowAnyException();
    }

    private StandardEnvironment environmentWithMountedSecrets() throws IOException {
        Files.writeString(secrets.resolve("db-password"), "from-the-file");
        Files.writeString(secrets.resolve("oidc-client-secret"), "from-the-file");
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        environment.getPropertySources().addLast(new ConfigTreePropertySource(
                "Config resource 'configtree [" + secrets + "]'", secrets));
        // As in a real start: Spring's view over every other source, which names each of their keys again.
        ConfigurationPropertySources.attach(environment);
        return environment;
    }

    /** The packaged application.yaml, as Spring names it: it holds the secrets only as placeholders for the files. */
    private static MapPropertySource packagedConfig() {
        return new MapPropertySource("Config resource 'class path resource [application.yaml]' via location "
                + "'optional:classpath:/'", Map.of("spring.datasource.password", "${db-password}",
                "spring.datasource.url", "${MANTLEKEEP_BFF_DB_URL}"));
    }
}
