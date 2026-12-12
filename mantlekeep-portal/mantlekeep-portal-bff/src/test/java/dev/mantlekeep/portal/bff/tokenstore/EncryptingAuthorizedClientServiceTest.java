package dev.mantlekeep.portal.bff.tokenstore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.client.JdbcOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;

/** Reads oauth2_authorized_client in a real Postgres: no readable token may be there. */
@EnabledIfEnvironmentVariable(named = "BFF_TEST_JDBC_URL", matches = ".+")
class EncryptingAuthorizedClientServiceTest {

    private static final String ACCESS = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJrZWx2aW4iLCJ0eXAiOiJhY2Nlc3MifQ.YWNjZXNz";
    private static final String REFRESH = "eyJhbGciOiJIUzUxMiJ9.eyJzdWIiOiJrZWx2aW4iLCJ0eXAiOiJyZWZyZXNoIn0.cmVmcmVzaA";
    private static final String PRINCIPAL = "at-rest-test-kate";

    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(System.getenv("BFF_TEST_JDBC_URL")));
    private final ClientRegistration registration = ClientRegistration.withRegistrationId("keycloak")
            .clientId("portal-bff").authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
            .authorizationUri("http://issuer.invalid/auth").tokenUri("http://issuer.invalid/token").build();
    private final EncryptingAuthorizedClientService store = new EncryptingAuthorizedClientService(
            new JdbcOAuth2AuthorizedClientService(jdbc, new InMemoryClientRegistrationRepository(registration)),
            new TokenCipher(KeyRings.of("k1")));

    @BeforeEach
    void createSchemaAndForgetThePrincipal() {
        ResourceDatabasePopulator schema = new ResourceDatabasePopulator(new ClassPathResource("schema/portal-bff.sql"));
        schema.setSeparator("^;");
        schema.execute(jdbc.getDataSource());
        jdbc.update("DELETE FROM oauth2_authorized_client WHERE principal_name LIKE 'at-rest-test-%'");
    }

    @Test
    void theTableHoldsNoReadableToken() {
        store.saveAuthorizedClient(authorizedClient(), new TestingAuthenticationToken(PRINCIPAL, null));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT access_token_value, refresh_token_value FROM oauth2_authorized_client WHERE principal_name = ?",
                PRINCIPAL);
        String storedAccess = new String((byte[]) row.get("access_token_value"), StandardCharsets.UTF_8);
        String storedRefresh = new String((byte[]) row.get("refresh_token_value"), StandardCharsets.UTF_8);

        assertThat(storedAccess).startsWith("v1:k1:").doesNotContain(ACCESS).doesNotContain("eyJ");
        assertThat(storedRefresh).startsWith("v1:k1:").doesNotContain(REFRESH).doesNotContain("eyJ");
    }

    @Test
    void theSameReplicaOrAnotherLoadsThePlainTokensBack() {
        store.saveAuthorizedClient(authorizedClient(), new TestingAuthenticationToken(PRINCIPAL, null));

        OAuth2AuthorizedClient loaded = store.loadAuthorizedClient("keycloak", PRINCIPAL);

        assertThat(loaded.getAccessToken().getTokenValue()).isEqualTo(ACCESS);
        assertThat(loaded.getRefreshToken().getTokenValue()).isEqualTo(REFRESH);
        assertThat(loaded.getAccessToken().getScopes()).containsExactlyInAnyOrder("openid", "profile");
    }

    @Test
    void aRowCopiedToAnotherPrincipalDoesNotOpen() {
        store.saveAuthorizedClient(authorizedClient(), new TestingAuthenticationToken(PRINCIPAL, null));
        jdbc.update("INSERT INTO oauth2_authorized_client SELECT client_registration_id, 'at-rest-test-attacker', "
                + "access_token_type, access_token_value, access_token_issued_at, access_token_expires_at, "
                + "access_token_scopes, refresh_token_value, refresh_token_issued_at, created_at "
                + "FROM oauth2_authorized_client WHERE principal_name = ?", PRINCIPAL);

        assertThatThrownBy(() -> store.loadAuthorizedClient("keycloak", "at-rest-test-attacker"))
                .isInstanceOf(TokenSealException.class);
    }

    private OAuth2AuthorizedClient authorizedClient() {
        Instant issued = Instant.now().minusSeconds(5);
        OAuth2AccessToken access = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, ACCESS, issued,
                issued.plusSeconds(300), Set.of("openid", "profile"));
        return new OAuth2AuthorizedClient(registration, PRINCIPAL, access, new OAuth2RefreshToken(REFRESH, issued));
    }
}
