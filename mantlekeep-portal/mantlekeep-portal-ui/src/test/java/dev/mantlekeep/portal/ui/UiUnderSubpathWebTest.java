package dev.mantlekeep.portal.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.mantlekeep.portal.ui.shell.ShellVersion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * A portal served under the edge's subpath {@code /cobalt/} (a gateway's shape): the edge strips it and names it in
 * X-Forwarded-Prefix. Every address the browser is given, the shell's files, its host endpoints, the home redirect and the
 * refusal page, stays under the subpath; reached directly, nothing changes; a prefix from anyone but the edge changes nothing.
 */
@SpringBootTest(properties = {"mantlekeep.portal.trusted-proxies=127.0.0.1", "mantlekeep.portal.ui.home-path=/screens/sample/"})
@AutoConfigureMockMvc
class UiUnderSubpathWebTest {

    private static final String V = ShellVersion.packaged().id() + "/";

    @Autowired
    MockMvc browser;

    @Test
    void theRootLeadsToTheHomeScreenUnderTheSubpath() throws Exception {
        browser.perform(fromTheEdge(get("/")).accept(MediaType.TEXT_HTML))
                .andExpect(status().isFound()).andExpect(header().string("Location", "/cobalt/screens/sample/"));
    }

    @Test
    void thePagesLoadTheShellFromUnderTheSubpath() throws Exception {
        String page = body(fromTheEdge(get("/shell/portal.html")).accept(MediaType.TEXT_HTML));
        assertThat(page).contains("src=\"/cobalt/shell/" + V + "portal.js\"").contains("href=\"/cobalt/shell/" + V + "tokens.css\"")
                .contains("href=\"/cobalt/shell/" + V + "brand.css\"").doesNotContain("\"/shell/");
        assertThat(body(fromTheEdge(get("/shell/sign-out.html")))).contains("src=\"/cobalt/shell/" + V + "sign-out.js\"");
    }

    @Test
    void theHostEndpointsAndTheHomeLinkAreUnderTheSubpath() throws Exception {
        browser.perform(fromTheEdge(get("/shell/host.json"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.home").value("/cobalt/")).andExpect(jsonPath("$.me").value("/cobalt/api/shell/me"))
                .andExpect(jsonPath("$.events").value("/cobalt/api/shell/events"))
                .andExpect(jsonPath("$.signIn").value("/cobalt/api/login"))
                .andExpect(jsonPath("$.signOut").value("/cobalt/api/logout"))
                .andExpect(jsonPath("$.apps").value("/cobalt/apps/")).andExpect(jsonPath("$.screens").value("/cobalt/screens/"));
    }

    @Test
    void theRefusalPageLoadsFromUnderTheSubpath() throws Exception {
        String refusal = body(fromTheEdge(get("/shell/forbidden.html")));
        assertThat(refusal).contains("href=\"/cobalt/\"").contains("href=\"/cobalt/shell/" + V + "sign-out.html\"")
                .doesNotContain("\"/shell/");
    }

    @Test
    void reachedDirectlyNothingIsPrefixed() throws Exception {
        browser.perform(get("/shell/host.json")).andExpect(jsonPath("$.home").value("/"))
                .andExpect(jsonPath("$.me").value("/api/shell/me"));
        browser.perform(get("/").accept(MediaType.TEXT_HTML))
                .andExpect(status().isFound()).andExpect(header().string("Location", "/screens/sample/"));
    }

    @Test
    void aPrefixFromAnyoneButTheEdgeChangesNothing() throws Exception {
        browser.perform(get("/shell/host.json").header("X-Forwarded-Prefix", "/elsewhere").with(request -> {
            request.setRemoteAddr("192.168.4.50");
            return request;
        })).andExpect(jsonPath("$.me").value("/api/shell/me"));
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return browser.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static MockHttpServletRequestBuilder fromTheEdge(MockHttpServletRequestBuilder request) {
        return request.header("X-Forwarded-Prefix", "/cobalt").header("X-Forwarded-Host", "edge.test:28000")
                .header("X-Forwarded-Proto", "http");
    }
}
