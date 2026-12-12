package dev.mantlekeep.portal.bff.shell;

import dev.mantlekeep.portal.bff.forwarded.PortalPathFilter;
import dev.mantlekeep.portal.bff.nav.HomeView;
import dev.mantlekeep.portal.bff.portal.PortalNav;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The shell's API: the signed-in person, the app list and this portal's nav. Transport only; the view answers. */
@RestController
@RequestMapping("/api/shell")
public class ShellController {

    private final ShellView view;

    public ShellController(ShellView view) {
        this.view = view;
    }

    @GetMapping("/me")
    public SignedInUser me(OAuth2AuthenticationToken authentication) {
        return view.signedInUser(authentication);
    }

    @GetMapping("/apps")
    public List<ShellApp> apps() {
        return view.apps();
    }

    /** This portal's components and views, filtered by the person's roles on the server, as browser paths. */
    @GetMapping("/nav")
    public PortalNav nav(OAuth2AuthenticationToken authentication, HttpServletRequest request) {
        return view.nav(authentication).under(PortalPathFilter.browserPath(request));
    }

    /** What needs the person now (the Overview's rows), folded from the children's summaries, as browser paths. */
    @GetMapping("/home")
    public HomeView home(OAuth2AuthenticationToken authentication, HttpServletRequest request) {
        return view.home(authentication).under(PortalPathFilter.browserPath(request));
    }

    /** The CSRF field for the sign-out FORM: a form parameter must hold the masked token, not the cookie's. */
    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("parameterName", token.getParameterName(), "token", token.getToken());
    }

    @ExceptionHandler(LoginTokensMissingException.class)
    public ResponseEntity<Map<String, String>> signInAgain() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "sign in again"));
    }
}
