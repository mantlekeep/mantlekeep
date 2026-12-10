package dev.mantlekeep.portal.bff.portal;

import java.util.List;
import java.util.regex.Pattern;

/**
 * One page of a component, at {@code path} under the component's route; open to anyone holding one of
 * {@code roles} (empty: everyone the component is open to). A blank path is the component's root.
 */
public record PortalView(String label, String path, List<String> roles) {

    private static final Pattern SAFE_PATH = Pattern.compile("/(?:[A-Za-z0-9._~-]+/)*[A-Za-z0-9._~-]*");

    public PortalView {
        path = path == null || path.isBlank() ? "/" : path.strip();
        if (!SAFE_PATH.matcher(path).matches() || path.contains("/../") || path.endsWith("/..")) {
            throw new IllegalArgumentException("a portal view path is a plain path under its component: " + path);
        }
        roles = Roles.normalise(roles);
        label = label == null || label.isBlank() ? null : label.strip();
    }
}
