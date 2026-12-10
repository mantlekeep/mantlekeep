package dev.mantlekeep.portal.bff.portal;

import java.net.URI;

/** A link to the OTHER portal (its own deployment): a label and an http(s) URL; a blank URL is no link. */
public record PortalLink(String label, String url) {

    public PortalLink {
        url = url == null ? "" : url.strip();
        if (!url.isEmpty()) {
            String scheme = URI.create(url).getScheme();
            if (!"https".equals(scheme) && !"http".equals(scheme)) {
                throw new IllegalArgumentException("a portal link is an http(s) URL: " + url);
            }
        }
        label = label == null || label.isBlank() ? url : label.strip();
    }

    boolean isSet() {
        return !url.isEmpty();
    }
}
