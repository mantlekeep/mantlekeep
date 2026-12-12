package dev.mantlekeep.portal.bff.portal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PortalNavComponentTest {

    @Test
    void aComponentKeepsItsOwnCopyOfItsViews() {
        List<PortalNav.View> views = new ArrayList<>(List.of(new PortalNav.View("Home", "/a/")));
        PortalNav.Component component = new PortalNav.Component("a", "A", views);
        views.add(new PortalNav.View("Later", "/a/later"));
        assertThat(component.views()).hasSize(1);
        assertThatThrownBy(() -> component.views().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void noViewsAtAllIsAnEmptyList() {
        assertThat(new PortalNav.Component("a", "A", null).views()).isEmpty();
    }
}
