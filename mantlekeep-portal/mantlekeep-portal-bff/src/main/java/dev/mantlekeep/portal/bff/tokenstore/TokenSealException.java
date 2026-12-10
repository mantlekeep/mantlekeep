package dev.mantlekeep.portal.bff.tokenstore;

/** A stored token value that cannot be opened: unknown key, wrong owner, tampered, or not sealed. */
public class TokenSealException extends RuntimeException {

    public TokenSealException(String message) {
        super(message);
    }

    public TokenSealException(String message, Throwable cause) {
        super(message, cause);
    }
}
