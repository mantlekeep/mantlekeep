// Sign-out is posted from a SHELL page, under the shell's CSP (whose form-action allows the IdP's
// end-session redirect); a child page's CSP may not allow it.
import { Leaving, signOut } from "./host.js";
import { forget } from "./menu-memory.js";

// The tab's remembered menu goes first: the next person to sign in here must never see this one's rail.
forget();
try {
  await signOut();
} catch (error) {
  // A Leaving is the browser already on its way to the sign-in or the refusal page; anything else is said in words.
  if (!(error instanceof Leaving)) {
    document.querySelector(".note").textContent = "Sign-out did not complete (" + error.message + "). Reload this page to try again.";
  }
}
