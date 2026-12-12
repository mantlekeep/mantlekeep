package dev.mantlekeep.portal.bff.nav;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import dev.mantlekeep.portal.bff.portal.PortalAccess;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** An app's page the portal served the person is recorded as opened; a refused page, an API call or a product is not. */
class AppOpenRecorderTest {

    private final PortalAccess portal = mock(PortalAccess.class);
    private final PersonNav personNav = mock(PersonNav.class);
    private final AppOpenRecorder recorder = new AppOpenRecorder(portal, personNav);
    private final Authentication kate = new TestingAuthenticationToken("kate", "n/a", "OIDC_USER");

    @AfterEach
    void forgetThePerson() {
        SecurityContextHolder.clearContext();
    }

    private void open(String accept, int status) throws Exception {
        when(portal.appOpenedBy("/apps/dash-starter/")).thenReturn(Optional.of("/apps/dash-starter/"));
        SecurityContextHolder.getContext().setAuthentication(kate);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/apps/dash-starter/");
        request.addHeader("Accept", accept);
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(status);
        recorder.doFilter(request, response, new MockFilterChain());
    }

    @Test
    void anAppsPageServedToThePersonIsRecorded() throws Exception {
        open("text/html,application/xhtml+xml", 200);
        verify(personNav, timeout(2000)).opened(kate, "/apps/dash-starter/");
    }

    @Test
    void aRefusedPageOrAnApiCallIsNot() throws Exception {
        open("text/html", 403);
        open("application/json", 200);
        Thread.sleep(200);
        verifyNoInteractions(personNav);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isEqualTo(kate);
    }
}
