package dev.mantlekeep.portal.bff;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationExcludeFilter;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * The portal BFF library: the one OIDC client, the API the shell calls, and the reverse proxy to child apps. An app
 * that depends on this library gets all of it and writes only its main. A default bean is declared
 * {@code @ConditionalOnMissingBean} (or is a port), so an app or the framework's domain layer replaces one by
 * declaring its own bean of the same type; an auto-configuration ordered {@code before} this one wins.
 */
@AutoConfiguration
@EnableScheduling
@Import(PortalBffProperties.class)
@ComponentScan(excludeFilters = @ComponentScan.Filter(type = FilterType.CUSTOM, classes = AutoConfigurationExcludeFilter.class))
public class PortalBffAutoConfiguration {
}
