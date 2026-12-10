package dev.mantlekeep.portal.bff.forwarded;

import dev.mantlekeep.portal.bff.portal.PortalManifest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * The portal's own path on the direct port ({@link PortalPathFilter}). It runs right after the edge's
 * forwarded headers are read, so it knows whether an edge's subpath (a context path) is already in force,
 * and before the session, security and every handler.
 */
@Configuration(proxyBeanMethods = false)
public class PortalPathConfiguration {

    @Bean
    public FilterRegistrationBean<PortalPathFilter> portalPath(PortalManifest manifest) {
        FilterRegistrationBean<PortalPathFilter> registration =
                new FilterRegistrationBean<>(new PortalPathFilter(manifest.id()));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        return registration;
    }
}
