package dev.mantlekeep.portal.bff.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/** Sign-in returns to a path of THIS portal and nowhere else (the open-redirect guard). */
class ReturnPathTest {

    @ParameterizedTest
    @ValueSource(strings = {"https://elsewhere.example/", "//elsewhere.example/x", "/\\elsewhere.example", "%2F%2Felsewhere.example",
        "/%2F%2Felsewhere.example", "/%5Celsewhere.example", "elsewhere", "javascript:alert(1)", "/a/../../b", "/a/%2e%2e/b",
        "/a b", "/a\r\nSet-Cookie: x=y", ""})
    void anythingButAPlainPathOfThePortalIsRefused(String to) {
        assertThat(ReturnPath.under(to, "")).as(to).isEmpty();
    }

    @Test
    void aMissingReturnPathIsRefused() {
        assertThat(ReturnPath.under(null, "")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/screens/apps/", "/screens/apps/?scope=payments%2Fcards&app=api", "/apps/deploys/approvals",
        "/screens/apps/?next=https://elsewhere.example"})
    void aPathOfAPortalAtTheRootIsKept(String to) {
        assertThat(ReturnPath.under(to, "")).contains(to);
    }

    @Test
    void underAnEdgesSubpathOnlyThatSubpathIsKept() {
        assertThat(ReturnPath.under("/cobalt/screens/apps/", "/cobalt")).contains("/cobalt/screens/apps/");
        assertThat(ReturnPath.under("/cobalt", "/cobalt")).contains("/cobalt");
        assertThat(ReturnPath.under("/granite/", "/cobalt")).as("another portal's path").isEmpty();
        assertThat(ReturnPath.under("/cobaltx/", "/cobalt")).as("a longer name is not the subpath").isEmpty();
    }
}
