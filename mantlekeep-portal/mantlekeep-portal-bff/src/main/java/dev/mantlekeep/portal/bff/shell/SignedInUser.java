package dev.mantlekeep.portal.bff.shell;

import java.time.Instant;
import java.util.List;

/**
 * Who the shell shows as signed in. Names only: never a token. {@code contract} is this BFF's API contract number
 * ({@link ApiContract}), so the UI can tell it is too old for the BFF it is paired with.
 */
public record SignedInUser(String username, String displayName, List<String> groups, Instant loginTokenExpiresAt,
        int contract) {

    public SignedInUser(String username, String displayName, List<String> groups, Instant loginTokenExpiresAt) {
        this(username, displayName, groups, loginTokenExpiresAt, ApiContract.NUMBER);
    }

    public SignedInUser {
        groups = groups == null ? List.of() : List.copyOf(groups);
        if (displayName == null || displayName.isBlank()) {
            displayName = username;
        }
    }
}
