package dev.mantlekeep.portal.bff.session;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Wraps Spring Session's filter (ordered just before it) and binds a per-request memo, so the
 * request reads its session from the database once: see {@link RequestScopedSessionRepository}.
 */
public final class SessionReadOnceFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            ScopedValue.where(RequestScopedSessionRepository.READ_THIS_REQUEST,
                    RequestScopedSessionRepository.newRequestMemo()).call(() -> {
                        chain.doFilter(request, response);
                        return null;
                    });
        } catch (IOException | ServletException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ServletException(e);
        }
    }
}
