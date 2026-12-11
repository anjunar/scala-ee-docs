// The static export: every page rendered to target/static/<path>/index.html, with the site's files beside them, for
// a host without a Node.js process. DOCS_BASE names the path the host serves it under.
import { cp, mkdir, rm, writeFile } from "node:fs/promises"
import { dirname, join } from "node:path"

import { assertBuilt, base, loadSite, project, siteRoot } from "./site.mjs"

assertBuilt()
const out = join(project, "target", "static")
const site = await loadSite()

await rm(out, { recursive: true, force: true })
await cp(siteRoot, out, { recursive: true })

const paths = [...site.paths()]
for (const path of paths) {
  const page = await site.renderPage(base + path, base)
  if (page.status !== 200) throw new Error(`${path} answered ${page.status}`)
  const file = path === "/" ? join(out, "index.html") : join(out, path.slice(1), "index.html")
  await mkdir(dirname(file), { recursive: true })
  await writeFile(file, page.html, "utf8")
}
const missing = await site.renderPage(base + "/404", base)
await writeFile(join(out, "404.html"), missing.html, "utf8")
await writeFile(join(out, ".nojekyll"), "", "utf8")

console.log(`${paths.length} pages in ${out}`)
