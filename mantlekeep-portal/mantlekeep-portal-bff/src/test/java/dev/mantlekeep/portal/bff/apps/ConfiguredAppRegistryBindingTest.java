package dev.mantlekeep.portal.bff.apps;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/** The children bind from config exactly as the running BFF binds them, old config included. */
class ConfiguredAppRegistryBindingTest {

    @Test
    void configWrittenBeforeChildTokensStillLoadsAndGivesNoToken() {
        ConfiguredAppRegistry registry = bind(Map.of(
                "mantlekeep.portal.apps[0].id", "stub",
                "mantlekeep.portal.apps[0].upstream", "http://127.0.0.1:38200"));

        ChildApp stub = registry.find("stub").orElseThrow();
        assertThat(stub.label()).isEqualTo("stub");
        assertThat(stub.tokenSettings()).isEmpty();
        assertThat(stub.pathPrefix()).as("old config keeps today's routing").isEqualTo(PathPrefix.STRIP);
    }

    @Test
    void aChildThatServesUnderItsOwnRouteKeepsThePrefix() {
        ConfiguredAppRegistry registry = bind(Map.of(
                "mantlekeep.portal.apps[0].id", "nextjs-starter",
                "mantlekeep.portal.apps[0].upstream", "http://127.0.0.1:38202",
                "mantlekeep.portal.apps[0].path-prefix", "keep"));

        assertThat(registry.find("nextjs-starter").orElseThrow().pathPrefix()).isEqualTo(PathPrefix.KEEP);
    }

    @Test
    void aChildWithAnAudienceGetsItsScopeDefaultedToThatAudience() {
        ConfiguredAppRegistry registry = bind(Map.of(
                "mantlekeep.portal.apps[0].id", "risk",
                "mantlekeep.portal.apps[0].upstream", "http://risk.fe-quants.svc:3000",
                "mantlekeep.portal.apps[0].token.issuer", "keycloak-exchange",
                "mantlekeep.portal.apps[0].token.audience", "portal-child-risk"));

        ChildTokenSettings token = registry.find("risk").orElseThrow().tokenSettings().orElseThrow();
        assertThat(token.audience()).isEqualTo("portal-child-risk");
        assertThat(token.scope()).isEqualTo("portal-child-risk");
    }

    @Test
    void anExplicitScopeIsKept() {
        ConfiguredAppRegistry registry = bind(Map.of(
                "mantlekeep.portal.apps[0].id", "risk",
                "mantlekeep.portal.apps[0].upstream", "http://risk.fe-quants.svc:3000",
                "mantlekeep.portal.apps[0].token.issuer", "keycloak-exchange",
                "mantlekeep.portal.apps[0].token.audience", "portal-child-risk",
                "mantlekeep.portal.apps[0].token.scope", "risk-audience"));

        assertThat(registry.find("risk").orElseThrow().tokenSettings().orElseThrow().scope()).isEqualTo("risk-audience");
    }

    @Test
    void aTokenSectionWithoutAnAudienceIsRefusedAtStartNotAtTheFirstRequest() {
        assertThatThrownBy(() -> bind(Map.of(
                "mantlekeep.portal.apps[0].id", "risk",
                "mantlekeep.portal.apps[0].upstream", "http://risk.fe-quants.svc:3000",
                "mantlekeep.portal.apps[0].token.issuer", "keycloak-exchange",
                "mantlekeep.portal.apps[0].token.scope", "risk-audience")))
                .isInstanceOf(BindException.class)
                .rootCause().hasMessageContaining("needs the audience the child verifies");
    }

    @Test
    void aTokenIsPortalIssuedByDefaultAndItsAudienceIsTheChildsId() {
        ConfiguredAppRegistry registry = bind(Map.of(
                "mantlekeep.portal.apps[0].id", "risk",
                "mantlekeep.portal.apps[0].upstream", "http://risk.fe-quants.svc:3000",
                "mantlekeep.portal.apps[0].token.issuer", "portal"));

        ChildTokenSettings token = registry.find("risk").orElseThrow().tokenSettings().orElseThrow();
        assertThat(token.issuer()).isEqualTo(TokenIssuer.PORTAL);
        assertThat(token.audience()).isEqualTo("risk");
    }

    @Test
    void aConfigWithAnotherAudienceAndNoIssuerIsRefusedAtStartNamingTheExchange() {
        assertThatThrownBy(() -> bind(Map.of(
                "mantlekeep.portal.apps[0].id", "deploys",
                "mantlekeep.portal.apps[0].upstream", "http://127.0.0.1:28094",
                "mantlekeep.portal.apps[0].token.audience", "deploys-client")))
                .isInstanceOf(BindException.class)
                .rootCause().hasMessageContaining("token.issuer: keycloak-exchange");
    }

    @Test
    void aUiOnlyComponentNamesItsBundleAndCannotKeepThePrefix() {
        ConfiguredAppRegistry registry = bind(Map.of(
                "mantlekeep.portal.apps[0].id", "admissions",
                "mantlekeep.portal.apps[0].upstream", "http://estate.portals.svc:8092",
                "mantlekeep.portal.apps[0].bundle", "admissions"));
        assertThat(registry.find("admissions").orElseThrow().componentBundle()).contains("admissions");

        assertThatThrownBy(() -> bind(Map.of(
                "mantlekeep.portal.apps[0].id", "admissions",
                "mantlekeep.portal.apps[0].upstream", "http://estate.portals.svc:8092",
                "mantlekeep.portal.apps[0].bundle", "admissions",
                "mantlekeep.portal.apps[0].path-prefix", "keep")))
                .isInstanceOf(BindException.class).rootCause().hasMessageContaining("UI-only component");
    }

    private static ConfiguredAppRegistry bind(Map<String, String> properties) {
        return new Binder(new MapConfigurationPropertySource(properties))
                .bindOrCreate("mantlekeep.portal", ConfiguredAppRegistry.class);
    }
}
