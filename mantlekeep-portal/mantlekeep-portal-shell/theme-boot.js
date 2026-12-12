// Applies the saved theme before first paint (no flash). Load it in <head>, NOT deferred.
// An external file, because the shell's CSP allows no inline script.
try {
  const saved = localStorage.getItem("mantle-theme");
  if (saved === "light" || saved === "dark") document.documentElement.dataset.theme = saved;
} catch { /* no storage: follow the OS */ }
