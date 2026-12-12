package dev.mantlekeep.portal.bff.events;

import static org.assertj.core.api.Assertions.assertThat;

import dev.mantlekeep.portal.bff.portal.NavNode;
import dev.mantlekeep.portal.bff.portal.PortalNav;
import dev.mantlekeep.portal.bff.portal.YourApp;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Only what changed travels: one badge is one row; a new page names the row it sits under; a page gone is its id. */
class NavDiffTest {

    private static final String DASH_STARTER = "Dash starter";
    private static final Instant NOW = Instant.parse("2026-10-26T10:00:00Z");

    private static NavNode deploys(Integer waiting, List<NavNode> views) {
        NavNode product = new NavNode("product", "deploys", "Deploys", "▶", null, null, null, null, null, null, null, false, views);
        return waiting == null ? product : product.withCount(waiting, waiting + " waiting for you, just now", "critical");
    }

    private static NavNode view(String label, String href) {
        return NavNode.leaf("view", "deploys", label, null, href);
    }

    private final List<NavNode> before = List.of(NavNode.leaf("home", null, "Overview", "◎", "/beta/"),
            deploys(null, List.of(view("All runs", "/beta/apps/deploys/"))));

    @Test
    void theSameMenuIsNoChange() {
        assertThat(NavDiff.between(before, before, NOW).isEmpty()).isTrue();
    }

    @Test
    void anApprovalWaitingChangesOneRowWithoutItsChildren() {
        List<NavNode> after = List.of(before.get(0), deploys(1, List.of(view("All runs", "/beta/apps/deploys/"))));
        NavDiff diff = NavDiff.between(before, after, NOW);
        assertThat(diff.changed()).hasSize(1);
        NavDiff.Row row = diff.changed().getFirst();
        assertThat(row.node().countWords()).isEqualTo("1 waiting for you, just now");
        assertThat(row.node().children()).as("its rows travel only if they changed").isEmpty();
        assertThat(row.id()).isEqualTo("product|deploys|||Deploys");
        assertThat(diff.added()).isEmpty();
        assertThat(diff.removed()).isEmpty();
        assertThat(diff.at()).isEqualTo(NOW);
    }

    @Test
    void yourAppsTravelWholeWhenTheyChangeAndNotOtherwise() {
        YourApp dash = new YourApp(DASH_STARTER, "/alpha/apps/dash-starter/", "payments/ledger", false);
        YourApp next = new YourApp("Next.js starter", "/alpha/apps/nextjs-starter/", "payments/cards", false);
        PortalNav nav = new PortalNav(null, null, null, null, before, List.of(next, dash));
        assertThat(NavDiff.between(nav, nav, NOW).isEmpty()).isTrue();
        PortalNav opened = nav.withYourApps(List.of(new YourApp(DASH_STARTER, dash.href(), dash.scope(), true), next));
        NavDiff diff = NavDiff.between(nav, opened, NOW);
        assertThat(diff.isEmpty()).isFalse();
        assertThat(diff.yourApps()).extracting(YourApp::label).containsExactly(DASH_STARTER, "Next.js starter");
        assertThat(diff.changed()).isEmpty();
    }

    @Test
    void aPageNewlyOpenNamesItsParentAndAPageGoneIsItsId() {
        List<NavNode> after = List.of(before.get(0),
                deploys(null, List.of(view("Approvals", "/beta/apps/deploys/approvals"))));
        NavDiff diff = NavDiff.between(before, after, NOW);
        assertThat(diff.added()).singleElement().satisfies(row -> {
            assertThat(row.node().label()).isEqualTo("Approvals");
            assertThat(row.parent()).isEqualTo("product|deploys|||Deploys");
        });
        assertThat(diff.removed()).containsExactly("view|deploys|/beta/apps/deploys/||All runs");
        assertThat(diff.changed()).isEmpty();
    }
}
