package dev.mantlekeep.portal.ui.shell;

import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * How the browser keeps the shell's packaged files. Under
 * {@code /shell/<version>/}: a year, {@code immutable}, since another release is another path. Under the plain
 * {@code /shell/}, for a page that still names it: {@code no-cache} with the version as the ETag, so a revisit is a 304.
 * {@code Last-Modified} is never sent: it is the jar's build time, which a reproducible build may repeat.
 * The files this host writes (host.json, brand.css, the hosted pages) are controllers, which outrank these handlers
 * at the versioned path too: never kept a year, since a deployment's palette changes without a new shell.
 */
@Configuration(proxyBeanMethods = false)
public class ShellFilesConfiguration implements WebMvcConfigurer {

    private static final String PACKAGED = "classpath:/META-INF/resources/shell/";
    private static final Duration A_YEAR = Duration.ofDays(365);

    private final ShellVersion version;

    public ShellFilesConfiguration(ShellVersion version) {
        this.version = version;
    }

    /** The packaged shell's version, read once at start. Static: this configurer's own constructor takes it. */
    @Bean
    public static ShellVersion shellVersion() {
        return ShellVersion.packaged();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/shell/" + version.id() + "/**").addResourceLocations(PACKAGED)
                .setCacheControl(CacheControl.maxAge(A_YEAR).cachePublic().immutable())
                .setUseLastModified(false).setEtagGenerator(resource -> version.id());
        registry.addResourceHandler("/shell/**").addResourceLocations(PACKAGED)
                .setCacheControl(CacheControl.noCache())
                .setUseLastModified(false).setEtagGenerator(resource -> version.id());
    }
}
