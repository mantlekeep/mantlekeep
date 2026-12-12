package dev.mantlekeep.portal.bff.portal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Which portal THIS deployment is ({@code mantlekeep.portal.manifest}): one BFF image, deployed once per
 * portal (Alpha, Beta). Who may enter it (at least one group: never everyone), the components it shows and,
 * per component and per
 * view, who may open them. Roles are any-of and match the person's groups and realm roles ({@link PersonRoles}).
 * {@code home} is the first rail item; {@code teamApps}, when declared, the derived team tree.
 */
@ConfigurationProperties("mantlekeep.portal.manifest")
public record PortalManifest(String id, String label, List<String> roles, @Nullable PortalLink switchTo,
        List<PortalComponent> components, PortalHome home, @Nullable PortalTeamApps teamApps) {

    private static final Pattern PORTAL_ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,62}");

    public PortalManifest {
        id = id == null || id.isBlank() ? "portal" : id.strip();
        if (!PORTAL_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("a portal id is lower-case letters, digits and dashes: " + id);
        }
        label = label == null || label.isBlank() ? id : label.strip();
        roles = Roles.normalise(roles);
        switchTo = switchTo == null || !switchTo.isSet() ? null : switchTo;
        home = home == null ? PortalHome.OVERVIEW : home;
        components = nested(components == null ? List.of() : components, teamApps);
        if (teamApps != null) {
            String appsComponent = teamApps.appsComponent();
            teamApps = teamApps.pagesAt(components.stream().filter(component -> component.appId().equals(appsComponent))
                    .findFirst().orElseThrow().rootHref());
        }
        if (roles.isEmpty()) {
            // Fail closed: an empty list would let everyone signed in to the realm enter (Roles.allow).
            throw new IllegalArgumentException("portal " + id + " names no group that may enter it "
                    + "(mantlekeep.portal.manifest.roles, MANTLEKEEP_BFF_PORTAL_ROLES): an empty list would open it to everyone signed in");
        }
    }

    /** The component with this app id, if the manifest lists it. */
    public Optional<PortalComponent> component(String appId) {
        return components.stream().filter(component -> component.appId().equals(appId)).findFirst();
    }

    /**
     * Checks the tree the components describe and fills an inheriting instance's views from its product. A typo in
     * {@code instance-of} or {@code scope}'s component must not silently become a product: it refuses the start.
     */
    private static List<PortalComponent> nested(List<PortalComponent> listed, @Nullable PortalTeamApps teamApps) {
        Map<String, PortalComponent> byId = new HashMap<>();
        for (PortalComponent component : listed) {
            if (byId.put(component.appId(), component) != null) {
                throw new IllegalArgumentException("portal component listed twice: " + component.appId());
            }
        }
        List<PortalComponent> resolved = new ArrayList<>(listed.size());
        for (PortalComponent component : listed) {
            String parentId = component.instanceOf();
            if (parentId != null) {
                PortalComponent product = byId.get(parentId);
                if (product == null) {
                    throw new IllegalArgumentException(PortalComponent.REFUSAL_PREFIX + component.appId() + " is an instance of " + parentId
                            + ", which this portal does not list");
                }
                if (product.instanceOf() != null || product.scope() != null) {
                    throw new IllegalArgumentException(PortalComponent.REFUSAL_PREFIX + component.appId() + " is an instance of " + parentId
                            + ", which is not a product (an instance nests one level under its product)");
                }
            }
            if (component.scope() != null && teamApps == null) {
                throw new IllegalArgumentException(PortalComponent.REFUSAL_PREFIX + component.appId() + " names a scope, but this portal "
                        + "declares no team-apps block to place it under");
            }
            resolved.add(component.inheritsViews() ? component.withViews(byId.get(parentId).views()) : component);
        }
        if (teamApps != null && !byId.containsKey(teamApps.appsComponent())) {
            throw new IllegalArgumentException("team-apps.apps-component names " + teamApps.appsComponent()
                    + ", which this portal does not list");
        }
        return List.copyOf(resolved);
    }
}
