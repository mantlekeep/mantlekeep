package dev.mantlekeep.portal.bff.security;

import dev.mantlekeep.portal.bff.forwarded.PortalPathFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

/**
 * After sign-in, back to the page the person was on ({@link SignInController}), or the portal's root when there was
 * none. The remembered page is checked again here: the session is the only thing that held it, and it only ever
 * leaves this portal's own paths.
 */
final class ReturnToPage implements AuthenticationSuccessHandler {

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication person) throws IOException {
        String portalPath = PortalPathFilter.browserPath(request);
        HttpSession session = request.getSession(false);
        Object remembered = session == null ? null : session.getAttribute(SignInController.RETURN_TO);
        if (session != null) {
            session.removeAttribute(SignInController.RETURN_TO);
        }
        String back = remembered instanceof String page ? ReturnPath.under(page, portalPath).orElse(null) : null;
        response.sendRedirect(back != null ? back : portalPath + "/");
    }
}
