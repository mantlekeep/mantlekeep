package dev.mantlekeep.portal.bff.apps;

/**
 * What a child expects of its path under the portal, {@code /<portal>/apps/<id>}. STRIP (the default): the
 * child serves at its root and reads its route from X-Forwarded-Prefix, as Spring does (a shared component
 * that several portals serve). KEEP: the child serves under that whole path itself, as a
 * Next.js team app with {@code basePath: '/<portal>/apps/<id>'} does, so it receives the path whole.
 */
public enum PathPrefix {
    STRIP,
    KEEP
}
