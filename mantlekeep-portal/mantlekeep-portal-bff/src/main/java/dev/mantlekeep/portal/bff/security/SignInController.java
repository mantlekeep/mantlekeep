package dev.mantlekeep.portal.bff.security;

import dev.mantlekeep.portal.bff.forwarded.PortalPathFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Where the shell sends a signed-out person: {@code /api/login?to=<the page they were on>}. Remembers the page (a path
 * under this portal and nothing else, {@link ReturnPath}) in the session and starts the Keycloak login; the login's
 * own paths are under {@code /api} too. A {@code to} that is not a path of this portal is refused (400), never followed.
 * Also where a failed login lands ({@code ?error}): a 401 in words, not a generated page. Transport only.
 */
@RestController
public class SignInController {

    static final String PATH = "/api/login";
    static final String START = "/api/oauth2/authorization/" + SecurityConfiguration.LOGIN_REGISTRATION;
    /** The session attribute that holds the page to come back to. */
    static final String RETURN_TO = SignInController.class.getName() + ".returnTo";

    @GetMapping(PATH)
    public ResponseEntity<Map<String, String>> signIn(@RequestParam(name = "to", required = false) String to,
            @RequestParam(name = "error", required = false) String error, HttpServletRequest request) {
        if (error != null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "sign-in failed"));
        }
        String portalPath = PortalPathFilter.browserPath(request);
        Optional<String> back = to == null ? Optional.of(portalPath + "/") : ReturnPath.under(to, portalPath);
        if (back.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "to is a path of this portal"));
        }
        request.getSession().setAttribute(RETURN_TO, back.get());
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(request.getContextPath() + START)).build();
    }
}
