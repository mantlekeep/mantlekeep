package dev.mantlekeep.portal.ui.shell;

import dev.mantlekeep.portal.ui.PortalLook;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

/**
 * The two shell files this host writes rather than packages: {@code host.json} (endpoints and this deployment's
 * look, under the path the portal is reached under) and {@code brand.css} (the deployment's palette file when configured, else the shell's empty default, so
 * MANTLE's tokens stand). Both read once, at start: they change only at deploy. Each answers under the plain
 * {@code /shell/} and under the versioned {@code /shell/<version>/} the shell's modules resolve them from, always
 * {@code no-cache} with an ETag of what was written, so a revisit is a 304 and a redeployed palette is seen at once.
 */
@RestController
public class ShellHostController {

    private static final String DEFAULT_BRAND_CSS = "META-INF/resources/shell/brand.css";
    private static final MediaType CSS = new MediaType("text", "css", StandardCharsets.UTF_8);

    private final ShellSettings settings;
    private final PortalLook look;
    private final byte[] brandCss;
    private final String brandCssTag;
    private final JsonMapper json = JsonMapper.builder().build();

    public ShellHostController(ShellSettings settings, PortalLook look) {
        this.settings = settings;
        this.look = look;
        byte[] configured = settings.readBrandCss();
        this.brandCss = configured != null ? configured : packagedDefault();
        this.brandCssTag = digest(brandCss);
    }

    @GetMapping(path = {"/shell/host.json", "/shell/{version}/host.json"}, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> host(HttpServletRequest request) {
        String host = json.writeValueAsString(ShellHost.of(settings, look, request.getContextPath()));
        return ResponseEntity.ok().cacheControl(CacheControl.noCache())
                .eTag(digest(host.getBytes(StandardCharsets.UTF_8))).body(host);
    }

    @GetMapping(path = {"/shell/brand.css", "/shell/{version}/brand.css"})
    public ResponseEntity<byte[]> brandCss() {
        return ResponseEntity.ok().contentType(CSS).cacheControl(CacheControl.noCache()).eTag(brandCssTag).body(brandCss);
    }

    private static String digest(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content), 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every JDK has SHA-256", e);
        }
    }

    private static byte[] packagedDefault() {
        try (var stream = new ClassPathResource(DEFAULT_BRAND_CSS).getInputStream()) {
            return stream.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("the shell's brand.css is not packaged (" + DEFAULT_BRAND_CSS + ")", e);
        }
    }
}
