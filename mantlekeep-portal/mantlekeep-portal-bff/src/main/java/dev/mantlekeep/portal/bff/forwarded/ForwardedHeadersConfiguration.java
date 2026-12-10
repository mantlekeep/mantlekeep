package dev.mantlekeep.portal.bff.forwarded;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Serving under an edge's subpath ({@code mantlekeep.portal.trusted-proxies}, env MANTLEKEEP_BFF_TRUSTED_PROXIES: the edge's
 * IP addresses). Unset, nothing is registered and {@code server.forward-headers-strategy} alone decides, as
 * before. Set, keep that strategy {@code none}: this filter is then the one reader of forwarded headers, and
 * it runs first, before the session, security and every handler.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnExpression("'${mantlekeep.portal.trusted-proxies:}'.trim() != ''")
public class ForwardedHeadersConfiguration {

    @Bean
    public FilterRegistrationBean<TrustedProxyForwardedHeaderFilter> trustedProxyForwardedHeaders(
            @Value("${mantlekeep.portal.trusted-proxies}") List<String> trustedProxies) {
        FilterRegistrationBean<TrustedProxyForwardedHeaderFilter> registration =
                new FilterRegistrationBean<>(new TrustedProxyForwardedHeaderFilter(trustedProxies));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
