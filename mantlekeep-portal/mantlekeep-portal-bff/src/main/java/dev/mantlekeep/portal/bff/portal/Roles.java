package dev.mantlekeep.portal.bff.portal;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/** A role list from config: any-of; empty means everyone signed in. */
final class Roles {

    private Roles() {}

    static List<String> normalise(List<String> roles) {
        return roles == null ? List.of()
                : roles.stream().filter(Objects::nonNull).map(String::strip).filter(role -> !role.isEmpty()).distinct().toList();
    }

    /** Whether a person holding {@code held} satisfies a list that needs any one of {@code required}. */
    static boolean allow(List<String> required, Collection<String> held) {
        return required.isEmpty() || required.stream().anyMatch(held::contains);
    }
}
