try {
  const saved = localStorage.getItem("scala-ee-docs-theme");
  if (saved === "light" || saved === "dark") document.documentElement.setAttribute("data-theme", saved);
} catch (_) {}
