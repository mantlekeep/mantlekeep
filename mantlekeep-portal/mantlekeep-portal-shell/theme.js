// The shell owns dark/light: one value with a change event, PUSHED to every listener (the shell
// bar's shadow root does not inherit the page's data-theme) on a toggle, an OS flip, or another tab.
const STORAGE_KEY = "mantle-theme";
const CHANGED = "mantle-theme";
const osPrefersLight = window.matchMedia("(prefers-color-scheme: light)");

/** "light" or "dark": the person's choice, else the OS. */
export function currentTheme() {
  const chosen = document.documentElement.getAttribute("data-theme");
  if (chosen === "light" || chosen === "dark") return chosen;
  return osPrefersLight.matches ? "light" : "dark";
}

export function setTheme(theme) {
  document.documentElement.setAttribute("data-theme", theme);
  try { localStorage.setItem(STORAGE_KEY, theme); } catch (storageBlocked) { /* this page only */ }
  window.dispatchEvent(new CustomEvent(CHANGED, { detail: theme }));
}

export function toggleTheme() {
  setTheme(currentTheme() === "light" ? "dark" : "light");
}

/** Calls listener(theme) now and on every change. */
export function onThemeChange(listener) {
  const tell = () => listener(currentTheme());
  window.addEventListener(CHANGED, tell);
  osPrefersLight.addEventListener("change", tell);
  window.addEventListener("storage", (event) => {
    if (event.key !== STORAGE_KEY) return;
    if (event.newValue === "light" || event.newValue === "dark") {
      document.documentElement.setAttribute("data-theme", event.newValue);
    }
    tell();
  });
  tell();
}
