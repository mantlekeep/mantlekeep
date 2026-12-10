package dev.mantlekeep.portal.bff.secrets;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.ConfigTreePropertySource;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;

/**
 * The BFF's secrets come from mounted FILES and nowhere else. The
 * database password and the Keycloak client secret are files in {@code MANTLEKEEP_BFF_SECRETS_DIR} (a Kubernetes Secret
 * mounted read-only), read through Spring's config tree; the key rings are file paths of their own.
 *
 * <p>Spring would also take any of them from an environment variable ({@code DB_PASSWORD},
 * {@code SPRING_DATASOURCE_PASSWORD}), a system property, a command-line argument or the deployment's portal.yaml, and
 * a JDBC URL may hold {@code password=} itself. Each of those is a secret in a pod spec, a process listing or a
 * ConfigMap, so the start is refused, naming the key and where it came from. Runs after the config files are loaded.
 */
public final class SecretsFromMountedFiles implements EnvironmentPostProcessor, Ordered {

    /** The secret files, and the properties they feed. */
    public static final List<String> SECRET_KEYS = List.of("db-password", "oidc-client-secret", "spring.datasource.password",
            "spring.security.oauth2.client.registration.keycloak.client-secret");

    /** Connection strings that must never hold a password of their own. */
    static final List<String> CONNECTION_KEYS = List.of("spring.datasource.url", "mantlekeep.portal.events.listen-url",
            "MANTLEKEEP_BFF_DB_URL", "MANTLEKEEP_BFF_DB_LISTEN_URL");

    /** The packaged files (an app's application.yaml, the library's defaults): they name the secrets only as placeholders. */
    private static final List<String> PACKAGED_CONFIGS = List.of("class path resource [application.yaml]",
            "class path resource [mantlekeep-portal-bff.yaml]");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        List<String> refusals = new ArrayList<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            // The mounted files, the packaged placeholders, and Spring's view over all the others (which names every
            // key again under its own name, so it would point at the wrong source).
            if (source instanceof ConfigTreePropertySource
                    || PACKAGED_CONFIGS.stream().anyMatch(source.getName()::contains)
                    || ConfigurationPropertySources.isAttachedConfigurationPropertySource(source)) {
                continue;
            }
            for (String key : SECRET_KEYS) {
                if (source.containsProperty(key)) {
                    refusals.add(key + " (from " + source.getName() + ")");
                }
            }
        }
        for (String key : CONNECTION_KEYS) {
            String url = resolved(environment, key);
            if (url != null && url.toLowerCase(Locale.ROOT).contains("password=")) {
                refusals.add(key + " carries a password= of its own");
            }
        }
        if (!refusals.isEmpty()) {
            throw refusal(refusals);
        }
    }

    /** The start's refusal, one message wherever the secret was found (also used for a prefixed variable). */
    public static IllegalStateException refusal(List<String> refusals) {
        return new IllegalStateException("A secret may come only from a mounted file in MANTLEKEEP_BFF_SECRETS_DIR "
                + "(db-password, oidc-client-secret); refused: " + String.join("; ", refusals));
    }

    /** The value, or null when it is unset or names a placeholder nothing fills (that start fails on its own). */
    private static String resolved(ConfigurableEnvironment environment, String key) {
        try {
            return environment.getProperty(key);
        } catch (IllegalArgumentException unresolvable) {
            return null;
        }
    }

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER + 1;
    }
}
