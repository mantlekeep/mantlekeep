package dev.mantlekeep.portal.bff.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * Every refusal is JSON and nothing else: 401 {@code unauthenticated} (signed out), 403 {@code forbidden} (not open to
 * you, or a missing CSRF token). This BFF holds no page; the portal's UI app shows the person the shell's page for it.
 */
public final class JsonRefusals implements AuthenticationEntryPoint, AccessDeniedHandler {

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException signedOut)
            throws IOException {
        refuse(response, HttpServletResponse.SC_UNAUTHORIZED, "unauthenticated");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException refusal)
            throws IOException {
        refuse(response, HttpServletResponse.SC_FORBIDDEN, "forbidden");
    }

    /** Marks a refusal as this portal's own (never a child's), so the UI app shows the person the page for it. */
    public static final String MARKER = "X-Mantle-Refusal";

    private static void refuse(HttpServletResponse response, int status, String error) throws IOException {
        response.setStatus(status);
        response.setHeader(MARKER, "portal");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getOutputStream().write(("{\"error\":\"" + error + "\"}").getBytes(StandardCharsets.UTF_8));
    }
}
