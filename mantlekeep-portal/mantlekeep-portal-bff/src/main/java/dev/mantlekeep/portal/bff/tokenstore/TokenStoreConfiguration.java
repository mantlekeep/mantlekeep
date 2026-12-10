package dev.mantlekeep.portal.bff.tokenstore;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.oauth2.client.JdbcOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

/**
 * The login-token store every replica shares: Postgres through the sealing decorator. Never the
 * in-memory default (another replica would have no login) and never the plain JDBC table (plain text).
 * In front of it, a short per-replica cache of the opened tokens, so a request need not re-read them.
 */
@Configuration(proxyBeanMethods = false)
public class TokenStoreConfiguration {

    @Bean
    public TokenCipher tokenCipher(@Value("${mantlekeep.portal.token-store.key-file}") Path keyFile) {
        return new TokenCipher(TokenKeyRing.fromFile(keyFile));
    }

    @Bean
    public OAuth2AuthorizedClientService authorizedClientService(JdbcOperations jdbc,
            ClientRegistrationRepository registrations, TokenCipher tokenCipher,
            @Value("${mantlekeep.portal.token-store.cache-ttl}") Duration cacheTimeToLive) {
        OAuth2AuthorizedClientService sealed = new EncryptingAuthorizedClientService(
                new JdbcOAuth2AuthorizedClientService(jdbc, registrations), tokenCipher);
        return new CachingAuthorizedClientService(sealed, cacheTimeToLive, Clock.systemUTC());
    }
}
