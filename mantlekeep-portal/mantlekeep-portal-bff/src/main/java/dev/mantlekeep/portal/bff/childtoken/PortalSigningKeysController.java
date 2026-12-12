package dev.mantlekeep.portal.bff.childtoken;

import java.time.Duration;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The JWKS children verify this portal's tokens with: public keys only, so it needs no session. Served
 * OUTSIDE /apps/ (it is never a child's route) at {@value #PATH}; a child fetches it server to server from
 * the BFF's own Service (in-cluster) or loopback, never through the gateway. No key mounted: 404.
 */
@RestController
public class PortalSigningKeysController {

    public static final String PATH = "/internal/child-tokens/jwks.json";

    private final PortalSigningKeys keys;

    public PortalSigningKeysController(PortalSigningKeys keys) {
        this.keys = keys;
    }

    @GetMapping(PATH)
    public ResponseEntity<Map<String, Object>> jwks() {
        if (keys.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        // A short cache: a child that meets a new kid refetches anyway (the SDKs' cooldown).
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1))).body(keys.publicJwks());
    }
}
