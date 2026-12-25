// The colour theme the reader chose: set before anything is painted, and changed by the button in the header.
{
  const root = document.documentElement;
  const key = "scala-ee-docs-theme";
  const choose = (theme) => { if (theme === "light" || theme === "dark") root.setAttribute("data-theme", theme); };
  const saved = () => { try { return localStorage.getItem(key); } catch { return null; } };

  choose(saved());
  // A page that comes alive on a server takes from its document what it has not said itself.
  new MutationObserver(() => { if (!root.hasAttribute("data-theme")) choose(saved()); })
    .observe(root, { attributes: true, attributeFilter: ["data-theme"] });

  document.addEventListener("click", (event) => {
    if (!event.target.closest(".site-theme-toggle")) return;
    const now = root.getAttribute("data-theme") ?? (matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light");
    const next = now === "dark" ? "light" : "dark";
    choose(next);
    try { localStorage.setItem(key, next); } catch {}
  });
}
