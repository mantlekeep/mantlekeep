// The menu this tab last drew: the host's settings, who the
// person is and their nav, so the next page draws its rail at once and then checks it with the portal. Only what the
// person already sees (labels and links), never a token. In sessionStorage: this tab only, gone when it closes;
// forgotten at sign-out, and replaced when the portal names someone else. Keyed by this shell's own address, so a
// new release (a new /shell/<version>/) never draws an old one's menu. A browser that refuses storage just waits.
const PREFIX = "mantle-shell:menu:";
const KEY = PREFIX + new URL("host.json", import.meta.url).pathname;

/** What this tab last drew, or null. */
export function recall() {
  try {
    const memory = JSON.parse(sessionStorage.getItem(KEY) ?? "null");
    return memory?.config && memory.person && memory.nav ? memory : null;
  } catch {
    return null; // refused or unreadable: the page reads the portal first, as with no memory
  }
}

export function remember(config, person, nav) {
  try {
    sessionStorage.setItem(KEY, JSON.stringify({ config, person, nav }));
  } catch {
    // Full or refused: the next page reads the portal first, as it would without a memory.
  }
}

/** Every remembered menu in this tab, whatever release drew it: at sign-out. */
export function forget() {
  try {
    for (const key of Object.keys(sessionStorage)) if (key.startsWith(PREFIX)) sessionStorage.removeItem(key);
  } catch {
    // Nothing was stored.
  }
}
