// The development server: files of target/site as they are, every other path rendered by the site's module.
// PORT (8140) and DOCS_BASE (empty) set where; after "sbt assets" a reload shows the new build.
import { createServer } from "node:http"
import { readFile } from "node:fs/promises"
import { extname, join, normalize } from "node:path"

import { assertBuilt, base, loadSite, siteRoot } from "./site.mjs"

const port = Number(process.env.PORT ?? 8140)
const types = {
  ".js": "text/javascript; charset=utf-8",
  ".map": "application/json; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".svg": "image/svg+xml",
  ".png": "image/png",
  ".html": "text/html; charset=utf-8",
  ".txt": "text/plain; charset=utf-8",
  ".woff2": "font/woff2"
}

assertBuilt()

const server = createServer(async (request, response) => {
  try {
    const url = new URL(request.url, "http://localhost")
    if (base && url.pathname !== base && !url.pathname.startsWith(base + "/")) {
      response.writeHead(302, { Location: base + "/" }).end()
      return
    }
    const path = decodeURIComponent(url.pathname.slice(base.length)) || "/"
    const kind = types[extname(path)]
    if (kind) {
      const file = normalize(join(siteRoot, path))
      if (!file.startsWith(siteRoot)) throw Object.assign(new Error("outside"), { code: "ENOENT" })
      const body = await readFile(file)
      response.writeHead(200, { "Content-Type": kind, "Cache-Control": "no-cache" }).end(body)
      return
    }
    const site = await loadSite()
    const page = await site.renderPage(request.url, base)
    response.writeHead(page.status, { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" }).end(page.html)
  } catch (error) {
    if (error.code === "ENOENT") response.writeHead(404, { "Content-Type": "text/plain" }).end("Not found\n")
    else {
      console.error(error)
      response.writeHead(500, { "Content-Type": "text/plain" }).end("The page could not be rendered.\n")
    }
  }
})

server.listen(port, "127.0.0.1", () => console.log(`Scala EE Docs on http://localhost:${port}${base}/`))
for (const signal of ["SIGINT", "SIGTERM"]) process.once(signal, () => server.close(() => process.exit(0)))
