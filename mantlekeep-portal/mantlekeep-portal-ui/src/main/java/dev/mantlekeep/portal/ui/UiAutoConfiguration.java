package dev.mantlekeep.portal.ui;

import dev.mantlekeep.portal.ui.shell.ShellSettings;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationExcludeFilter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * The portal UI library: serves the shell at {@code /shell/}, the portal's page and the screens at
 * {@code /screens/<id>/}, puts the shell's page policy on them, and shows a refused page as the shell's page. It
 * forwards {@code /api/**} and {@code /apps/**} to the portal's BFF (each UI app's settings name the routes), so the
 * browser sees ONE origin. It holds no access rule and no token. An app extends it by declaring its own bean.
 */
@AutoConfiguration
@EnableConfigurationProperties({PortalLook.class, ShellSettings.class})
@ComponentScan(excludeFilters = @ComponentScan.Filter(type = FilterType.CUSTOM, classes = AutoConfigurationExcludeFilter.class))
public class UiAutoConfiguration {
}
