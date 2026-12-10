package dev.mantlekeep.portal.bff.nav;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** Recent apps in a real Postgres: newest first, an open again moves it up, five kept per person, people apart. */
@EnabledIfEnvironmentVariable(named = "BFF_TEST_JDBC_URL", matches = ".+")
class JdbcRecentAppsTest {

    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(System.getenv("BFF_TEST_JDBC_URL")));
    private final JdbcRecentApps recent = new JdbcRecentApps(jdbc);

    @BeforeEach
    void createSchemaAndForgetTheTestPeople() {
        ResourceDatabasePopulator schema = new ResourceDatabasePopulator(new ClassPathResource("schema/portal-bff.sql"));
        schema.setSeparator("^;");
        schema.execute(jdbc.getDataSource());
        jdbc.update("DELETE FROM portal_recent_app WHERE person LIKE 'recent-test-%'");
    }

    @Test
    void newestFirstAndAnOpenAgainMovesItUp() throws InterruptedException {
        recent.opened("recent-test-kate", "/apps/nextjs-starter/");
        Thread.sleep(5);
        recent.opened("recent-test-kate", "/apps/dash-starter/");
        Thread.sleep(5);
        recent.opened("recent-test-kate", "/apps/nextjs-starter/");
        assertThat(recent.recent("recent-test-kate")).containsExactly("/apps/nextjs-starter/", "/apps/dash-starter/");
        assertThat(recent.recent("recent-test-cara")).isEmpty();
    }

    @Test
    void fiveAreKeptPerPerson() throws InterruptedException {
        for (int app = 1; app <= 7; app++) {
            recent.opened("recent-test-kate", "/apps/app-" + app + "/");
            Thread.sleep(5);
        }
        assertThat(recent.recent("recent-test-kate")).containsExactly(
                "/apps/app-7/", "/apps/app-6/", "/apps/app-5/", "/apps/app-4/", "/apps/app-3/");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM portal_recent_app WHERE person = 'recent-test-kate'", Integer.class))
                .isEqualTo(RecentApps.KEEP);
    }
}
