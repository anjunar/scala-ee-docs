// The browser check: every page of a running site (npm run serve, or a static host) is loaded in Chromium, hydrated
// without a complaint, and reached again by a click on "Next"; the tabs, the navigation beside the page, the search and
// the headings beside the text are tried; the live examples are there and two of them work; the home page's module map
// and its two windows of Remote, and a code block's copy button too; on a narrow screen the navigation is a drawer.
// Usage: node tools/check.mjs [origin] [screenshot directory]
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

// 2. Every page by a click, in reading order: the router shows it without loading the document again.
where = "navigation"
const open = async (path) => {
  await page.goto(origin + base + path)
  await page.evaluate(() => window.docsReady)
}
const shown = async (path) => {
  await page.waitForFunction((expected) => location.pathname === expected, base + path)
  await page.waitForSelector("article h1")
}
const links = (selector) => page.locator(selector).evaluateAll((found) => found.filter((link) => link.checkVisibility()).map((link) => link.getAttribute("href")))
await open("/")
await page.evaluate(() => { window.sameDocument = true })
for (const path of paths.slice(1)) {
  where = `next ${path}`
  await page.locator(`.doc-pager__link--next[href="${base + path}"]`).click()
  await shown(path)
  await page.locator(`.doc-nav__link.active[href="${base + path}"]`).waitFor()
  if (!(await page.evaluate(() => window.sameDocument === true))) fail(where, "the document was loaded again")
}

// 2a. A tab leads to its area and is marked there.
where = "tabs"
for (const tab of await links(".doc-tabs__tab")) {
  await page.locator(`.doc-tabs__tab[href="${tab}"]`).click()
  await shown(tab.slice(base.length))
  const marked = await links(".doc-tabs__tab.is-current")
  if (marked.length !== 1 || marked[0] !== tab) fail(where, `on ${tab} the marked tabs are ${marked}`)
}

// 2b. The navigation shows a guide, and leads out of it to its area and to everything without leaving the page.
where = "guide"
await open("/guides/ui/forms")
const guide = await links(".doc-nav__link")
if (guide.some((link) => !link.startsWith(base + "/guides/ui"))) fail(where, "pages of other guides are listed")
if (guide.length > paths.length / 2) fail(where, `${guide.length} links are listed`)
const unfolded = await page.locator(".doc-nav__link").count()
const label = page.locator(".doc-nav__group", { hasText: "The basics" })
await label.click()
if ((await page.locator(".doc-nav__link").count()) >= unfolded) fail(where, "a group does not fold")
await page.locator(`.doc-crumbs a[href="${base}/guides/ui"]`).click()
await shown("/guides/ui")
await page.locator(`.doc-body a[href="${base}/guides/ui/state"]`).first().click()
await shown("/guides/ui/state")
await page.locator(".doc-nav__link.active", { hasText: "State" }).waitFor()
await page.locator(".doc-nav__back").click()
await page.locator(".doc-nav__link.is-here", { hasText: "UI" }).waitFor()
if (!(await links(".doc-nav__link")).includes(base + "/guides/orm")) fail(where, "one step out there are no other guides")
await page.locator(".doc-nav__back").click()
await page.locator(".doc-nav__area-title", { hasText: "Reference" }).waitFor()
if (!(await page.url()).endsWith("/guides/ui/state")) fail(where, "a step out left the page")
await page.locator(`.doc-nav__link[href="${base}/guides/ui"]`).click()
await shown("/guides/ui")
await page.locator(".doc-nav__heading", { hasText: "UI" }).waitFor()

// 2c. The search: the keys open it, choose and follow an answer; Escape closes it and gives the focus back.
where = "search"
await open("/")
await page.locator(".doc-search-button").focus()
await page.keyboard.press("Control+k")
await page.locator(".doc-search__input").waitFor()
await page.waitForFunction(() => document.activeElement.matches(".doc-search__input"))
await page.keyboard.type("orm transactions")
await page.locator(".doc-search__hit").first().waitFor()
if (shots) await page.screenshot({ path: join(shots, "search.png") })
const answers = await links(".doc-search__hit")
const wanted = answers.indexOf(base + "/guides/orm#transactions")
if (wanted < 0) fail(where, `the answers are ${answers.join(", ")}`)
for (let step = 0; step < wanted; step++) await page.keyboard.press("ArrowDown")
await page.keyboard.press("Enter")
await shown("/guides/orm")
await page.waitForFunction(() => !document.querySelector(".doc-search__panel"))
await page.waitForFunction(() => document.querySelector(".doc-toc a.is-reading")?.textContent === "Transactions")
const covered = await page.evaluate(() => document.getElementById("transactions").getBoundingClientRect().top - document.querySelector("header").getBoundingClientRect().bottom)
if (covered < 0) fail(where, `the heading jumped to is ${-covered}px below the header`)
await page.locator(".doc-search-button").click()
await page.locator(".doc-search__input").fill("xyzzy")
await page.locator(".doc-search__note").waitFor()
await page.keyboard.press("Escape")
await page.waitForFunction(() => document.activeElement.matches(".doc-search-button"))

// 2d. The headings beside the text follow the reader.
where = "headings"
await open("/guides/orm")
const last = await page.locator(".doc-toc a").last().textContent()
await page.evaluate(() => window.scrollTo({ top: document.documentElement.scrollHeight, behavior: "instant" }))
await page.waitForFunction((title) => document.querySelector(".doc-toc a.is-reading")?.textContent === title, last)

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

// Remote on the same page: what is added in one window is shown in the other, and an empty title is refused.
where = "remote"
if ((await page.locator(".doc-spot").count()) === 1) {
  const windows = page.locator(".doc-spot__window")
  const add = windows.first().locator("button")
  await windows.first().locator("form input").fill("Check the page")
  await add.click()
  await windows.last().locator("li", { hasText: "Check the page" }).waitFor()
  await add.click()
  await windows.first().locator(".doc-spot__problem", { hasText: "must not be blank" }).waitFor()
  if ((await windows.last().locator("li").count()) !== 3) fail(where, "the other window does not show three tasks")
  if (shots) await page.locator(".doc-spot").screenshot({ path: join(shots, "remote.png") })
} else fail(where, "the home page does not show Remote")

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

// 6. A narrow screen: the navigation is a drawer, and the headings unfold above the text.
where = "menu"
await page.setViewportSize({ width: 390, height: 780 })
await open("/guides/ui/forms")
const drawer = page.locator(".doc-sidebar__panel")
const button = page.locator("[aria-controls=doc-navigation]")
if (await drawer.isVisible()) fail(where, "the navigation is open before the button is pressed")
await button.click()
await page.waitForFunction(() => document.activeElement.closest(".doc-sidebar__panel"))
if (!(await drawer.isVisible())) fail(where, "the button does not open the navigation")
await page.waitForTimeout(300)
if (shots) await page.screenshot({ path: join(shots, "menu.png") })
const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
await page.keyboard.press("Shift+Tab")
if (!(await page.evaluate(() => Boolean(document.activeElement.closest(".doc-sidebar__panel"))))) fail(where, "Tab leaves the open navigation")
await page.keyboard.press("Escape")
await drawer.waitFor({ state: "hidden" })
if (!(await button.evaluate((element) => element === document.activeElement))) fail(where, "the focus is not back on the button")
await button.click()
await drawer.locator(".doc-nav__link", { hasText: "Calendar" }).click()
await shown("/guides/ui/calendar")
await drawer.waitFor({ state: "hidden" })
const headings = page.locator(".doc-toc ul")
if (await headings.isVisible()) fail(where, "the headings are unfolded before they are asked for")
await page.locator(".doc-toc__title").click()
await headings.locator("a").last().click()
await headings.waitFor({ state: "hidden" })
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
console.log(`check: ${paths.length} pages, ${live} live examples, tabs, navigation, search, headings, module map, Remote, copy and menu passed on ${origin}${base}`)
