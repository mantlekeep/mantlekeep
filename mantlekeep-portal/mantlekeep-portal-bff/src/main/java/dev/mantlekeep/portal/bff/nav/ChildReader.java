package dev.mantlekeep.portal.bff.nav;

import dev.mantlekeep.portal.bff.apps.ChildApp;
import java.util.Optional;
import org.springframework.security.core.Authentication;

/**
 * The PORT the nav reads a child through, AS THE PERSON: a GET of one path on the child's upstream with the
 * child's own token for that person (counts and memberships are the child's
 * answers, so the child's door decides what is counted). Empty when the child did not answer in time, refused,
 * or had no token: the nav then says "unknown", never a number.
 */
public interface ChildReader {

    Optional<String> read(ChildApp child, String path, Authentication person);
}
