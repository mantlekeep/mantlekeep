package dev.mantlekeep.portal.ui.forward;

/**
 * The response header by which the portal's BFF says a 401 or 403 is ITS OWN refusal (not signed in, not open to you),
 * which this UI app turns into the shell's page. A child app's own refusal carries none and is passed on untouched.
 * The name is the BFF library's ({@code JsonRefusals.MARKER}); the two libraries share no code, so it is written in both.
 */
final class RefusalMarker {

    static final String HEADER = "X-Mantle-Refusal";

    private RefusalMarker() {}
}
