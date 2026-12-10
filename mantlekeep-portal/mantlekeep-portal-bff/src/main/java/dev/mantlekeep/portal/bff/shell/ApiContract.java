package dev.mantlekeep.portal.bff.shell;

/**
 * The number of this BFF's API contract, published on {@code /api/shell/me}. Each UI image is built with the
 * lowest number it needs; a BFF with a lower one is said to be too old, in words, and the UI calls nothing new from
 * it. The API only grows (additive), so a UI never needs a URL version: it needs a number at least this high.
 */
public final class ApiContract {

    /** Raised only when the API gains something a newer UI relies on. */
    public static final int NUMBER = 1;

    private ApiContract() {}
}
