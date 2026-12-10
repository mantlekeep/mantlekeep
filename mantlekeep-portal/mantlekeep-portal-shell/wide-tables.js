// A `.scroll` wider than its card says so in words, just before it (a mark inside the scroller would scroll away with
// the table), and wears panel.css's fade on its cut edge until the reader reaches the end. A table that fits gets
// neither. Chrome only: the page's own content is never changed but for that one sentence. Lifted out of
// <mantle-shell> so the frame stays one concern per file.
import { element } from "./host.js";

const SCROLL_HINT = "wider than the screen — scrolls sideways";

/** Watches every `.scroll` inside `page` (a <mantle-shell>), now and as rows are added later. */
export function hintWideTables(page) {
  const measure = (scroller) => {
    const wider = scroller.scrollWidth > scroller.clientWidth + 1;
    const hint = scroller.previousElementSibling?.classList.contains("scroll__hint") ? scroller.previousElementSibling : null;
    if (wider && !hint) scroller.before(element("p", { class: "note scroll__hint" }, SCROLL_HINT));
    if (!wider && hint) hint.remove();
    if (wider) scroller.setAttribute("data-overflow", "true");
    else scroller.removeAttribute("data-overflow");
    scroller.toggleAttribute("data-at-end", wider && scroller.scrollLeft + scroller.clientWidth >= scroller.scrollWidth - 1);
  };
  const sizes = new ResizeObserver((entries) => entries.forEach((entry) => measure(entry.target)));
  const watched = new WeakSet();
  const follow = (scroller) => {
    if (!watched.has(scroller)) {
      watched.add(scroller);
      sizes.observe(scroller);
      scroller.addEventListener("scroll", () => measure(scroller), { passive: true });
    }
    measure(scroller);
  };
  // Rows a page adds later change the scroller's width without resizing it, so every change re-measures.
  const watch = () => {
    // A hint whose table the page took away goes with it.
    page.querySelectorAll(".scroll__hint").forEach((hint) => {
      if (!hint.nextElementSibling?.classList.contains("scroll")) hint.remove();
    });
    page.querySelectorAll(".scroll").forEach(follow);
  };
  new MutationObserver(watch).observe(page, { childList: true, subtree: true });
  watch();
}
