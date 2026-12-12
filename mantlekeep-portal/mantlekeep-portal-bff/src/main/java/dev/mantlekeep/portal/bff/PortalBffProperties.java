package dev.mantlekeep.portal.bff;

import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the library's {@code @ConfigurationProperties} records ({@code mantlekeep.portal.*}). Part of
 * {@link PortalBffAutoConfiguration}; also imported alone by an app's slice test that wires a few library beans.
 */
@Configuration(proxyBeanMethods = false)
@ConfigurationPropertiesScan
public class PortalBffProperties {
}
