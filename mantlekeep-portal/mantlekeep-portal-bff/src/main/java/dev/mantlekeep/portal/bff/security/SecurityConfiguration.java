package dev.mantlekeep.portal.bff.security;

import dev.mantlekeep.portal.bff.childtoken.ChildTokenIssuer;
import dev.mantlekeep.portal.bff.childtoken.PortalSigningKeysController;
import dev.mantlekeep.portal.bff.components.ComponentPaths;
import dev.mantlekeep.portal.bff.events.PersonNavStreams;
import dev.mantlekeep.portal.bff.identity.IdentityProviderGate;
import dev.mantlekeep.portal.bff.identity.LazyClientRegistrations;
import dev.mantlekeep.portal.bff.identity.SignOutAtIdentityProvider;
import dev.mantlekeep.portal.bff.portal.ChildOpens;
import dev.mantlekeep.portal.bff.portal.KnownOpens;
import dev.mantlekeep.portal.bff.portal.PortalAccess;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Who may reach what. Everything but the probes, the sign-in and the signing keys needs a signed-in session whose
 * roles enter THIS portal; a child path also needs the view that names it ({@link PortalAuthorization}). This BFF is
 * the API only, so every refusal is JSON ({@link JsonRefusals}): 401 not signed in, 403 signed in but not allowed; the
 * portal's UI app shows the person the page for it. The login lives under {@code /api}: {@code /api/login?to=} starts
 * it ({@link SignInController}), Keycloak comes back to {@code /api/login/oauth2/code/keycloak}, and the person
 * returns to the page they were on ({@link ReturnToPage}).
 * CSRF guards the shell's own POSTs and a UI-only component's API calls (no child server owns those); children
 * own theirs. Signing out also drops the child tokens. The JWKS children verify portal tokens with is public.
 */
@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {

    public static final String LOGIN_REGISTRATION = "keycloak";

    @Bean
    public SecurityFilterChain portalSecurity(HttpSecurity http, ClientRegistrationRepository registrations,
            ChildTokenIssuer childTokens, PortalAccess portal, ComponentPaths components,
            ObjectProvider<KnownOpens> knownOpens, ObjectProvider<PersonNavStreams> liveMenus,
            ObjectProvider<LazyClientRegistrations> lazyLogin) throws Exception {
        RequestMatcher childApps = PathPatternRequestMatcher.withDefaults().matcher("/apps/**");
        // The probes and the signing keys hold no person. The signing keys are public: a child fetches them server to
        // server, with no session. These are also the paths served while Keycloak is not resolved yet.
        RequestMatcher publicPaths = new OrRequestMatcher(
                PathPatternRequestMatcher.withDefaults().matcher("/actuator/health/**"),
                PathPatternRequestMatcher.withDefaults().matcher("/error"),
                PathPatternRequestMatcher.withDefaults().matcher(PortalSigningKeysController.PATH));
        // Keycloak not resolved yet (the IdP is down or slow): anything but the public paths is refused 503, the
        // sign-in included. The sign-in is open to the signed out, but it is NOT public in that sense.
        lazyLogin.ifAvailable(login -> http.addFilterBefore(new IdentityProviderGate(login, publicPaths),
                OAuth2AuthorizationRequestRedirectFilter.class));
        JsonRefusals refusals = new JsonRefusals();
        http.authorizeHttpRequests(requests -> requests
                        .requestMatchers(publicPaths).permitAll()
                        .requestMatchers(PathPatternRequestMatcher.withDefaults().matcher(SignInController.PATH)).permitAll()
                        .requestMatchers(childApps).access(PortalAuthorization.childPath(portal,
                                knownOpens.getIfAvailable(() -> person -> ChildOpens.EVERYTHING)))
                        .anyRequest().access(PortalAuthorization.entry(portal)))
                .requestCache(cache -> cache.requestCache(new NullRequestCache()))
                .oauth2Login(login -> login
                        .loginPage(SignInController.PATH)
                        .authorizationEndpoint(endpoint -> endpoint.baseUri("/api/oauth2/authorization"))
                        .redirectionEndpoint(endpoint -> endpoint.baseUri("/api/login/oauth2/code/*"))
                        .successHandler(new ReturnToPage()))
                .logout(logout -> logout
                        .logoutUrl("/api/logout")
                        .addLogoutHandler((request, response, person) -> forgetChildTokens(childTokens, person))
                        .addLogoutHandler((request, response, person) -> endLiveMenus(liveMenus, person))
                        .logoutSuccessHandler(signOut(registrations, lazyLogin)))
                .csrf(csrf -> csrf.spa().ignoringRequestMatchers(
                        new AndRequestMatcher(childApps, new NegatedRequestMatcher(components.apiCalls()))))
                .exceptionHandling(errors -> errors.accessDeniedHandler(refusals).authenticationEntryPoint(refusals));
        return http.build();
    }

    /** Signing out ends the person's child tokens on this replica at once; elsewhere they lapse within minutes. */
    private static void forgetChildTokens(ChildTokenIssuer childTokens, Authentication person) {
        if (person != null) {
            childTokens.forgetPerson(person.getName());
        }
    }

    /** Signing out ends the person's live menus on this replica: "signed out", never a menu that keeps updating. */
    private static void endLiveMenus(ObjectProvider<PersonNavStreams> liveMenus, Authentication person) {
        if (person != null) {
            liveMenus.ifAvailable(menus -> menus.end(person.getName()));
        }
    }

    private static LogoutSuccessHandler signOut(ClientRegistrationRepository registrations,
            ObjectProvider<LazyClientRegistrations> lazyLogin) {
        LazyClientRegistrations lazy = lazyLogin.getIfAvailable();
        return lazy != null ? new SignOutAtIdentityProvider(lazy, signOutAtKeycloak(registrations))
                : signOutAtKeycloak(registrations);
    }

    private static OidcClientInitiatedLogoutSuccessHandler signOutAtKeycloak(ClientRegistrationRepository registrations) {
        OidcClientInitiatedLogoutSuccessHandler handler = new OidcClientInitiatedLogoutSuccessHandler(registrations);
        handler.setPostLogoutRedirectUri("{baseUrl}/");
        return handler;
    }
}
