package dev.mantlekeep.portal.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.mantlekeep.portal.ui.shell.ShellVersion;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * The UI app as a browser meets it, with no BFF behind it: the shell and the portal's page, kept by the browser as
 * the frame's cache needs (a versioned path kept a year, the page itself never), under a strict page policy and with no token or secret
 * in anything served; the screens at {@code /screens/<id>/}; and the BFF's own paths never carrying the page policy.
 */
@SpringBootTest(properties = {"mantlekeep.portal.shell.brand-css=src/test/resources/shell/deployment-palette.css"})
@AutoConfigureMockMvc
class UiPagesWebTest {

    private static final String VERSION = ShellVersion.packaged().id();
    private static final String V = VERSION + "/";
    private static final String A_YEAR = "max-age=31536000";

    /** Every file the build packages from the shell that a page names, plus the two this host writes. */
    private static final List<String> SHELL_FILES = List.of("portal.html", "portal.js", "portal.css", "host.js", "contract.js",
            "theme.js", "theme-boot.js", "tokens.css", "shell-bar.js", "shell-bar.css", "sign-out.html", "sign-out.js",
            "forbidden.html", "icon.svg", "host.json", "component.css", "component.js", "brand.css", "panel.css", "frame.css",
            "chrome.js", "rail.js", "ui.js", "mantle-shell.js");

    @Autowired
    MockMvc browser;

    @Test
    void theRootIsTheShellsOwnPageNamingThisBuildsVersionedShell() throws Exception {
        String page = browser.perform(get("/").accept(MediaType.TEXT_HTML)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(page).contains("<mantle-shell>").contains("src=\"/shell/" + V + "portal.js\"")
                .contains("href=\"/shell/" + V + "tokens.css\"").doesNotContain("Signing in…");
    }

    @Test
    void thePagesNeedNoSessionBecauseTheyHoldNoDataTheShellAsksTheApiForIt() throws Exception {
        for (String path : List.of("/", "/shell/portal.html", "/shell/forbidden.html", "/shell/sign-out.html", "/shell/host.json")) {
            browser.perform(get(path)).andExpect(status().isOk());
        }
    }

    @Test
    void theShellPagesKeepAStrictPolicyAndCarryNoInlineCode() throws Exception {
        String policy = browser.perform(get("/shell/portal.html")).andReturn().getResponse().getHeader("Content-Security-Policy");
        // Lit's policy and no other: one name, never 'allow-duplicates', so nothing else can mint a TrustedHTML.
        assertThat(policy).contains("script-src 'self'").contains("style-src 'self'").contains("font-src 'self'")
                .contains("form-action 'self';").contains("require-trusted-types-for 'script'").endsWith("; trusted-types lit-html")
                .doesNotContain("allow-duplicates").doesNotContain("unsafe");
        for (String page : List.of("portal.html", "sign-out.html", "forbidden.html")) {
            String html = browser.perform(get("/shell/" + page)).andReturn().getResponse().getContentAsString();
            assertThat(html).as(page).doesNotContainPattern("<script(?![^>]*\\bsrc=)").doesNotContain("<style")
                    .doesNotContainPattern("\\son[a-z]+=").doesNotContain(" style=");
        }
    }

    @Test
    void noServedShellFileHoldsATokenOrSecret() throws Exception {
        Pattern secretLike = Pattern.compile("eyJ[A-Za-z0-9_-]{10,}|client[_-]?secret|access_token|refresh_token|Bearer |password",
                Pattern.CASE_INSENSITIVE);
        for (String file : SHELL_FILES) {
            String body = browser.perform(get("/shell/" + file)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).as(file).isNotEmpty().doesNotContainPattern(secretLike);
        }
    }

    @Test
    void whatThisAppOnlyForwardsNeverCarriesThePagePolicyBecauseItBelongsToTheirOwner() throws Exception {
        for (String path : List.of("/api/shell/me", "/apps/stub/x", "/actuator/health")) {
            MvcResult answer = browser.perform(get(path)).andReturn();
            assertThat(answer.getResponse().getHeader("Content-Security-Policy")).as(path).isNull();
        }
    }

    @Test
    void theHostFileNamesTheBffsSignInUnderApiAndWhereAScreensApiIs() throws Exception {
        browser.perform(get("/shell/host.json")).andExpect(status().isOk())
                .andExpect(jsonPath("$.signIn").value("/api/login")).andExpect(jsonPath("$.signInReturn").value("to"))
                .andExpect(jsonPath("$.signOut").value("/api/logout")).andExpect(jsonPath("$.me").value("/api/shell/me"))
                .andExpect(jsonPath("$.apps").value("/apps/")).andExpect(jsonPath("$.screens").value("/screens/"))
                .andExpect(jsonPath("$.needsContract").value(1)).andExpect(jsonPath("$.home").value("/"));
    }

    // ---- the screens

    @Test
    void aScreenIsServedAtItsIdWithTheShellsPolicyAndOnlyGet() throws Exception {
        browser.perform(get("/screens/sample")).andExpect(status().isFound()).andExpect(redirectedUrl("sample/"));
        MvcResult page = browser.perform(get("/screens/sample/").accept(MediaType.TEXT_HTML)).andExpect(status().isOk())
                .andExpect(header().exists("Content-Security-Policy")).andReturn();
        assertThat(page.getResponse().getContentAsString()).contains("Sample screen");
        browser.perform(get("/screens/sample/sample.js")).andExpect(status().isOk());
    }

    @Test
    void aFileTheBundleDoesNotHoldAndAScreenThatIsNotPackagedAreNotFound() throws Exception {
        browser.perform(get("/screens/sample/sample.test.mjs")).andExpect(status().isNotFound());
        browser.perform(get("/screens/elsewhere/")).andExpect(status().isNotFound());
    }

    // ---- how long the browser keeps the shell

    @Test
    void theVersionedShellIsKeptAYearAndNeverAskedForAgain() throws Exception {
        for (String file : new String[] {"mantle-shell.js", "host.js", "tokens.css", "frame.css", "icon.svg"}) {
            String kept = browser.perform(get("/shell/" + V + file)).andExpect(status().isOk())
                    .andReturn().getResponse().getHeader("Cache-Control");
            assertThat(kept).as(file).contains(A_YEAR).contains("public").contains("immutable").doesNotContain("no-store");
        }
    }

    @Test
    void theVendoredCarbonModulesThemeAndFontsAreKeptAYearWithTheirOwnTypes() throws Exception {
        Map<String, String> typeOf = Map.of("vendor/lit.js", "javascript", "vendor/frame.js", "javascript",
                "vendor/page.js", "javascript", "vendor/carbon-theme.css", "text/css", "vendor/plex.css", "text/css",
                "vendor/fonts/IBMPlexSans-Regular-Latin1.woff2", "font/woff2");
        for (Map.Entry<String, String> file : typeOf.entrySet()) {
            var answer = browser.perform(get("/shell/" + V + file.getKey())).andExpect(status().isOk()).andReturn().getResponse();
            assertThat(answer.getContentType()).as(file.getKey()).contains(file.getValue());
            assertThat(answer.getHeader("Cache-Control")).as(file.getKey()).contains(A_YEAR).contains("immutable");
        }
    }

    @Test
    void everyChunkAVendoredModuleImportsIsServedBesideItUnderTheSameVersion() throws Exception {
        String frame = browser.perform(get("/shell/" + V + "vendor/frame.js")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Matcher chunk = Pattern.compile("\"\\./(chunks/chunk-[A-Z0-9]+\\.js)\"").matcher(frame);
        int chunks = 0;
        while (chunk.find()) {
            chunks++;
            String kept = browser.perform(get("/shell/" + V + "vendor/" + chunk.group(1)))
                    .andExpect(status().isOk()).andReturn().getResponse().getHeader("Cache-Control");
            assertThat(kept).as(chunk.group(1)).contains("immutable");
        }
        assertThat(chunks).as("frame.js shares Lit and Carbon's common code as chunks").isPositive();
    }

    @Test
    void thePlainShellStillAnswersRevalidatedByEtagWithoutTheBuildTime() throws Exception {
        MvcResult first = browser.perform(get("/shell/mantle-shell.js")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-cache")).andExpect(header().doesNotExist("Last-Modified"))
                .andReturn();
        String tag = first.getResponse().getHeader("ETag");
        assertThat(tag).contains(VERSION);
        browser.perform(get("/shell/mantle-shell.js").header("If-None-Match", tag)).andExpect(status().isNotModified());
    }

    @Test
    void aVersionThisBuildIsNotIsNotFoundNeverTodaysFilesUnderItsName() throws Exception {
        browser.perform(get("/shell/000000000000/mantle-shell.js")).andExpect(status().isNotFound());
    }

    @Test
    void theDeploymentsPaletteIsNeverKeptAYearEvenUnderTheVersionedPath() throws Exception {
        for (String path : new String[] {"/shell/brand.css", "/shell/" + V + "brand.css"}) {
            MvcResult palette = browser.perform(get(path)).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-cache")).andReturn();
            assertThat(palette.getResponse().getContentAsString(StandardCharsets.UTF_8)).as(path).contains("--brand-accent: #b5462f");
            browser.perform(get(path).header("If-None-Match", palette.getResponse().getHeader("ETag")))
                    .andExpect(status().isNotModified());
        }
    }

    @Test
    void hostJsonIsRevalidatedAtBothPaths() throws Exception {
        for (String path : new String[] {"/shell/host.json", "/shell/" + V + "host.json"}) {
            MvcResult host = browser.perform(get(path)).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-cache")).andReturn();
            assertThat(host.getResponse().getContentAsString()).as(path).contains("\"nav\":\"/api/shell/nav\"");
            browser.perform(get(path).header("If-None-Match", host.getResponse().getHeader("ETag")))
                    .andExpect(status().isNotModified());
        }
    }

    @Test
    void theHostedPagesAreRenderedAtTheVersionedPathAndNameTheVersionedShell() throws Exception {
        String signOut = browser.perform(get("/shell/" + V + "sign-out.html")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(signOut).contains("src=\"/shell/" + V + "sign-out.js\"").doesNotContain("\"/shell/sign-out.js\"");
        String portal = browser.perform(get("/shell/portal.html").accept(MediaType.TEXT_HTML)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(portal).contains("src=\"/shell/" + V + "portal.js\"").contains("href=\"/shell/" + V + "tokens.css\"");
    }

    @Test
    void theRefusalPageNamesThePortalItIsRefusedIn() throws Exception {
        String refusal = browser.perform(get("/shell/forbidden.html")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(refusal).contains("This is not open to you in Alpha").contains("ask your admin");
    }
}
