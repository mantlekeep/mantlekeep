package dev.mantlekeep.portal.bff.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;

/** After sign-in the person goes back to the page they were on, or the portal's root, and never anywhere that is not this portal's. */
class ReturnToPageTest {

    private final ReturnToPage afterSignIn = new ReturnToPage();

    private String redirectAfterSignIn(Object remembered) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/login/oauth2/code/keycloak");
        MockHttpSession session = new MockHttpSession();
        if (remembered != null) {
            session.setAttribute(SignInController.RETURN_TO, remembered);
        }
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();
        afterSignIn.onAuthenticationSuccess(request, response, new TestingAuthenticationToken("kate", "n/a"));
        assertThat(session.getAttribute(SignInController.RETURN_TO)).as("kept once, used once").isNull();
        return response.getRedirectedUrl();
    }

    @Test
    void thePageTheyWereOnIsWhereTheyComeBackTo() throws Exception {
        assertThat(redirectAfterSignIn("/screens/apps/?scope=payments")).isEqualTo("/screens/apps/?scope=payments");
    }

    @Test
    void withNoPageRememberedTheyLandOnThePortalsRoot() throws Exception {
        assertThat(redirectAfterSignIn(null)).isEqualTo("/");
    }

    @Test
    void aRememberedPageThatIsNotThePortalsIsNeverFollowed() throws Exception {
        assertThat(redirectAfterSignIn("https://elsewhere.example/")).isEqualTo("/");
        assertThat(redirectAfterSignIn("//elsewhere.example/")).isEqualTo("/");
    }
}
