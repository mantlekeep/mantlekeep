package dev.mantlekeep.portal.bff.nav;

import dev.mantlekeep.portal.bff.apps.AppRegistry;
import dev.mantlekeep.portal.bff.portal.PortalAccess;
import dev.mantlekeep.portal.bff.portal.PortalManifest;
import dev.mantlekeep.portal.bff.portal.ScopeTree;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcOperations;

/**
 * The nav's beans: the team tree's source (a port; empty by default), the children's summaries and the per-person
 * nav that folds both into the portal's role-filtered tree. Each takes the system clock here, so a test hands them
 * a movable one; each has ONE constructor.
 */
@Configuration(proxyBeanMethods = false)
public class NavConfiguration {

    /** No team tree: the default when nothing plugs a {@link TeamAppsSource} in (the framework's domain layer does). */
    @Bean
    @ConditionalOnMissingBean
    public TeamAppsSource teamAppsSource() {
        return person -> new ScopeTree();
    }

    @Bean
    public Summaries summaries(PortalManifest manifest, AppRegistry registry, ChildReader reader) {
        return new Summaries(manifest, registry, reader, Clock.systemUTC());
    }

    /** What each child opens to a person; also the request check's memory of it ({@code KnownOpens}). */
    @Bean
    public ChildOpensReader childOpensReader(AppRegistry registry, ChildReader reader) {
        return new ChildOpensReader(registry, reader, Clock.systemUTC());
    }

    /** Each person's recent apps, in the BFF's own database; without one (a slice test), none are kept. */
    @Bean
    public RecentApps recentApps(ObjectProvider<JdbcOperations> jdbc) {
        JdbcOperations database = jdbc.getIfAvailable();
        return database == null ? RecentApps.NONE : new JdbcRecentApps(database);
    }

    @Bean
    public PersonNav personNav(PortalAccess portal, TeamAppsSource teamApps, Summaries summaries, ChildOpensReader opens,
            RecentApps recentApps) {
        return new PersonNav(portal, teamApps, summaries, opens, recentApps, Clock.systemUTC());
    }

    /** Records the app a person opens, after the page was served to them. */
    @Bean
    public AppOpenRecorder appOpenRecorder(PortalAccess portal, PersonNav personNav) {
        return new AppOpenRecorder(portal, personNav);
    }
}
