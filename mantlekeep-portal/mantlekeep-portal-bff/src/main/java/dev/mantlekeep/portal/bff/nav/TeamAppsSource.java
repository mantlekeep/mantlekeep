package dev.mantlekeep.portal.bff.nav;

import dev.mantlekeep.portal.bff.portal.ScopeTree;
import org.springframework.security.core.Authentication;

/**
 * The PORT the team tree comes through: the scopes a person is on and the apps under them, as the system of
 * record answers for that person. A deployment plugs in its own team directory; without one the tree is empty.
 * An empty tree is a legitimate answer (no team yet); one the source could not read is {@link ScopeTree#unknown()}.
 */
public interface TeamAppsSource {

    ScopeTree scopesFor(Authentication person);
}
