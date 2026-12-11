// What the development server and the static export share: where the linked site is, and its module.
import { existsSync, statSync } from "node:fs"
import { dirname, join, resolve } from "node:path"
import { fileURLToPath, pathToFileURL } from "node:url"

export const project = resolve(dirname(fileURLToPath(import.meta.url)), "..")
export const siteRoot = join(project, "target", "site")
export const mainModule = join(siteRoot, "assets", "main.js")

/** The base path the site is served under: empty at a host's root, such as /scala-ee-docs on a project page. */
export const base = (process.env.DOCS_BASE ?? "").replace(/\/+$/, "")

export function assertBuilt() {
  if (!existsSync(mainModule)) {
    throw new Error(`${mainModule} is missing: run "sbt assets" (or "sbt assetsRelease") first.`)
  }
}

/** The site's module as it is on disk now: a rebuilt bundle is loaded again, under its modification time. */
export async function loadSite() {
  const version = statSync(mainModule).mtimeMs
  return await import(`${pathToFileURL(mainModule).href}?v=${version}`)
}
