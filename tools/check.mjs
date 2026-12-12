// The browser check: every page of a running site (npm run serve, or a static host) is loaded in Chromium, hydrated
// without a complaint, and reached again by a click in the navigation; the live examples are there and two of them
// work; the home page's module map and a code block's copy button are tried. Usage: node tools/check.mjs [origin] [screenshot directory]
import { mkdirSync } from "node:fs"
import { createRequire } from "node:module"
import { join, resolve } from "node:path"

import { base, loadSite, project } from "./site.mjs"

const playwrightHome = process.env.SCALA_EE_PLAYWRIGHT_HOME ?? resolve(project, "..", "scala-ee-ui")
const { chromium } = createRequire(join(playwrightHome, "node_modules") + "/")("playwright")

const origin = (process.argv[2] ?? "http://localhost:8140").replace(/\/+$/, "")
const shots = process.argv[3]
const paths = [...(await loadSite()).paths()]
const failures = []
let live = 0
const fail = (where, what) => failures.push(`${where}: ${what}`)

const browser = await chromium.launch()
const context = await browser.newContext({ viewport: { width: 1360, height: 900 }, deviceScaleFactor: shots ? 2 : 1 })
await context.grantPermissions(["clipboard-read", "clipboard-write"], { origin })
const page = await context.newPage()
let where = ""
page.on("console", (message) => {
  if (message.type() === "error" || /hydration/i.test(message.text())) fail(where, `console: ${message.text()}`)
})
page.on("pageerror", (error) => fail(where, `error: ${error}`))
page.on("response", (response) => {
  if (response.status() >= 400) fail(where, `${response.status()} ${response.url()}`)
})

if (shots) mkdirSync(shots, { recursive: true })

// 1. Every page by its address: rendered by the server, then hydrated.
for (const path of paths) {
  where = path
  const response = await page.goto(origin + base + path)
  if (response.status() !== 200) fail(path, `status ${response.status()}`)
  const served = await response.text()
  if (!served.includes("<h1")) fail(path, "the server sent no page")
  await page.evaluate(() => window.docsReady)
  const title = await page.locator("article h1").textContent()
  if (!title) fail(path, "no title")
  const marked = await page.locator(".doc-nav__link.active").count()
  if (marked !== 1) fail(path, `${marked} navigation links are marked as the page shown`)
  const missing = await page.locator(".doc-missing").allTextContents()
  if (missing.length) fail(path, `live examples this site does not have: ${missing.join(", ")}`)
  live += await page.locator(".doc-live").count()
  if (shots) await page.screenshot({ path: join(shots, (path === "/" ? "home" : path.slice(1).replaceAll("/", "-")) + ".png"), fullPage: true })
}

// 2. Every page by a click: the router shows it without loading the document again.
where = "navigation"
await page.goto(origin + base + "/")
await page.evaluate(() => { window.docsReady.then(() => (window.sameDocument = true)) })
await page.waitForFunction(() => window.sameDocument === true)
for (const path of paths) {
  where = `click ${path}`
  await page.locator(`.doc-nav__link[href="${base + path}"]`).first().click()
  await page.waitForFunction((expected) => location.pathname === expected, base + path)
  await page.waitForSelector("article h1")
  if (!(await page.evaluate(() => window.sameDocument === true))) fail(where, "the document was loaded again")
}

// 3. The module map: pointing at a member names what it builds on.
where = "module map"
await page.goto(origin + base + "/")
await page.evaluate(() => window.docsReady)
if ((await page.locator(".doc-map").count()) === 1) {
  const legend = page.locator(".doc-map__legend")
  const before = await legend.textContent()
  await page.locator(".doc-map__member", { hasText: "JAX-RS" }).first().hover()
  await page.waitForFunction((text) => document.querySelector(".doc-map__legend").textContent !== text, before)
  const after = await legend.textContent()
  if (!after.includes("Reflection")) fail(where, `the legend says: ${after}`)
  if ((await page.locator(".doc-map__member.is-needed").count()) === 0) fail(where, "nothing is marked as needed")
  if (shots) await page.screenshot({ path: join(shots, "module-map.png") })
} else fail(where, "the home page has no module map")

// 4. A code block's button copies its code.
where = "copy"
const withCode = paths.find((path) => path.includes("quickstart")) ?? paths[0]
await page.goto(origin + base + withCode)
await page.evaluate(() => window.docsReady)
const block = page.locator(".doc-code").first()
if ((await block.count()) === 1) {
  await block.locator(".doc-code__copy").click()
  await page.waitForFunction(() => document.querySelector(".doc-code__copy").textContent !== "Copy")
  const copied = await page.evaluate(() => navigator.clipboard.readText())
  const shown = await block.locator("pre").textContent()
  if (copied !== shown) fail(where, "the clipboard does not hold the code shown")
} else fail(where, `${withCode} has no code block`)

// 5. The live examples: a button counts, and an editor writes what is typed into its document.
where = "live example"
if (paths.includes("/guides/ui")) {
  await page.goto(origin + base + "/guides/ui")
  await page.evaluate(() => window.docsReady)
  const counter = page.locator(".doc-live").first()
  const before = await counter.textContent()
  await counter.locator("button:enabled").first().click()
  if ((await counter.textContent()) === before) fail(where, "the counter does not count")
}
if (paths.includes("/guides/ui/ember/rich-text")) {
  await page.goto(origin + base + "/guides/ui/ember/rich-text")
  await page.evaluate(() => window.docsReady)
  const editor = page.locator(".doc-live").first()
  await editor.locator("[contenteditable=true] p").first().click()
  await page.keyboard.press("End")
  await page.keyboard.type(" Typed by the check.")
  if (!(await editor.locator(".demo-editor__source").textContent()).includes("Typed by the check."))
    fail(where, "the editor does not write what is typed")
}

// 6. A narrow screen: the navigation is a menu.
where = "menu"
await page.setViewportSize({ width: 390, height: 780 })
await page.goto(origin + base + "/")
await page.evaluate(() => window.docsReady)
if (await page.locator(".site-sidebar").isVisible()) fail(where, "the navigation is open before the button is pressed")
await page.locator(".site-menu-toggle").click()
if (!(await page.locator(".site-sidebar").isVisible())) fail(where, "the button does not open the navigation")
if (shots) await page.screenshot({ path: join(shots, "menu.png") })
const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
await page.locator(".site-menu-toggle").click()
for (const path of paths) {
  where = `narrow ${path}`
  await page.goto(origin + base + path)
  await page.evaluate(() => window.docsReady)
  const wide = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  if (wide > 1) fail(where, `the page is ${wide}px wider than the screen`)
  if (shots) await page.screenshot({ path: join(shots, "narrow-" + (path === "/" ? "home" : path.slice(1).replaceAll("/", "-")) + ".png"), fullPage: true })
}
if (overflow > 1) fail("menu", `the open menu is ${overflow}px wider than the screen`)

await browser.close()
if (failures.length) {
  failures.forEach((line) => console.error("FAIL " + line))
  process.exit(1)
}
console.log(`check: ${paths.length} pages, ${live} live examples, navigation, module map, copy and menu passed on ${origin}${base}`)
