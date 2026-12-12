package dev.mantlekeep.portal.ui.headers;

import org.jspecify.annotations.Nullable;

/**
 * The shell's CSP: own scripts, styles and fonts only, no inline code, and Trusted Types with ONE policy, Lit's
 * ({@code lit-html}). Lit keeps that policy private to its own module and passes it only the shell's
 * own template strings, and only scripts from this origin run at all, so no DOM sink (innerHTML and friends) takes
 * a string injected from anywhere else. Any other policy name is refused by the browser, and so is a second policy
 * by Lit's name once Lit has made it. A page header, applied to the UI app's own pages ({@link ShellPolicyFilter}).
 */
public final class ShellContentSecurityPolicy {

    /** The one Trusted Types policy the shell's pages may create: Lit's, which the vendored modules hold. */
    static final String LIT_POLICY = "lit-html";

    private ShellContentSecurityPolicy() {}

    /** The form-action allows the sign-out origin, because sign-out posts to /api/logout and is redirected there. */
    public static String forSignOutOrigin(@Nullable String signOutOrigin) {
        return String.join("; ",
                "default-src 'none'",
                "script-src 'self'",
                "style-src 'self'",
                "img-src 'self'",
                "font-src 'self'",
                "connect-src 'self'",
                "form-action 'self'" + (signOutOrigin == null ? "" : " " + signOutOrigin),
                "frame-ancestors 'none'",
                "base-uri 'none'",
                "require-trusted-types-for 'script'",
                "trusted-types " + LIT_POLICY);
    }
}
