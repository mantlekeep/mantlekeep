package dev.mantlekeep.portal.bff.portal;

import org.springframework.security.core.Authentication;

/**
 * What the children last answered a person about what they may open, from memory only: the request check's half of
 * {@code opens}, so a typed URL to a page a child said no to is refused before the child is called, and a request
 * never waits on a child. Nothing remembered is {@link ChildOpens#EVERYTHING}: the group rule, and the child decides.
 */
public interface KnownOpens {

    ChildOpens lastFor(Authentication person);
}
