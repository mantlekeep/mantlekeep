package dev.mantlekeep.portal.bff.childtoken;

/**
 * A child that must receive a token cannot get one, so it is not called at all. The message names the
 * child and an OAuth error code only: never a token, never a response body.
 */
public class ChildTokenUnavailableException extends RuntimeException {

    /** Why: the person must sign in again (401), or Keycloak would not exchange (502). */
    public enum Reason { SIGN_IN_AGAIN, EXCHANGE_REFUSED }

    private final Reason reason;

    public ChildTokenUnavailableException(Reason reason, String detail) {
        super(reason + ": " + detail, null, false, false);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
