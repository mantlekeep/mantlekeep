// Sign-out is posted from a SHELL page, under the shell's CSP (whose form-action allows the IdP's
// end-session redirect); a child page's CSP may not allow it.
import { signOut } from "./host.js";
import { forget } from "./menu-memory.js";

// The tab's remembered menu goes first: the next person to sign in here must never see this one's rail.
forget();
signOut();
