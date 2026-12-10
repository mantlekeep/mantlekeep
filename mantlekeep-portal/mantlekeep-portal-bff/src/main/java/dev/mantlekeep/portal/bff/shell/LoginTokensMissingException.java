package dev.mantlekeep.portal.bff.shell;

/** The session is signed in but its login tokens are gone (or no longer open): sign in again. */
public class LoginTokensMissingException extends RuntimeException {

    public LoginTokensMissingException(String principalName, Throwable cause) {
        super("no usable login tokens for " + principalName, cause);
    }
}
