// The browser check of a running site: the one on Node.js (npm run serve), a static host, or the one on the JVM (sbt
// "appJVM/run 8141"), whose pages are tried asleep, as the document that was sent, and alive.
//   - every page by its address, wide and narrow: rendered, brought to life without a complaint, its elements filled
//   - every page by a click on "Next", without loading the document again
//   - the tabs, the navigation beside the page, the search, the headings beside the text, the theme, and the navigation as
//     a drawer on a narrow screen
//   - what works in a page that is asleep as well: the live examples, the home page's pieces, a code block's button
// Usage: node tools/check.mjs [origin] [screenshot directory]
import { mkdirSync } from "node:fs"
import { createRequire } from "node:module"
import { join, resolve } from "node:path"

import { base, loadSite, project } from "./site.mjs"

const playwrightHome = process.env.SCALA_EE_PLAYWRIGHT_HOME ?? resolve(project, "..", "scala-ee-ui")
const { chromium } = createRequire(join(playwrightHome, "node_modules") + "/")("playwright")

const origin = (process.argv[2] ?? "http://localhost:8140").replace(/\/+$/, "")
const shots  = process.argv[3]
const paths  = [...(await loadSite()).paths()]
const failures = []
let live = 0

if (shots) mkdirSync(shots, { recursive: true })
const nameOf = (path) => (path === "/" ? "home" : path.slice(1).replaceAll("/", "-"))

const isRemote = (await (await fetch(`${origin}${base}/`)).text()).includes("data-ui-head=\"ui-remote\"")
/** How a page is opened: on a server of the JVM as the document alone, which wakes when it is touched, or alive. */
const kinds = isRemote ? ["asleep", "alive"] : ["here"]
const awake = kinds.at(-1)

const browser = await chromium.launch()

/** One reader with a browser window of their own. `body` gets what it needs, and says what is wrong with `fail`. */
const reader = async (name, kind, size, body) => {
  let where = name
  const fail    = (what) => failures.push(`${where}${isRemote ? ` (${kind})` : ""}: ${what}`)
  const begun   = performance.now()
  const context = await browser.newContext({ viewport: size, deviceScaleFactor: shots ? 2 : 1 })
  await context.grantPermissions(["clipboard-read", "clipboard-write"], { origin })
  const page = await context.newPage()
  page.on("console", (message) => {
    if (message.type() === "error" || /hydration/i.test(message.text())) fail(`console: ${message.text()}`)
  })
  page.on("pageerror", (error) => fail(`error: ${error}`))
  page.on("response", (response) => {
    if (response.status() >= 400) fail(`${response.status()} ${response.url()}`)
  })
  const state = () => page.evaluate(() => document.documentElement.getAttribute("data-ui-remote"))
  const it = {
    page, kind, fail,
    at: (what) => { where = what },
    /** Loads the page's document, and waits until it is as `kind` says. */
    open: async (path) => {
      const response = await page.goto(origin + base + path + (kind === "alive" ? "?live" : ""))
      if (response.status() !== 200) fail(`${path} answered ${response.status()}`)
      if (kind === "here") await page.evaluate(() => window.docsReady)
      if (kind === "alive") await page.waitForSelector("html[data-ui-remote=connected]")
      return response
    },
    shown: async (path) => {
      await page.waitForFunction((expected) => location.pathname === expected, base + path)
      await page.waitForSelector("article h1")
    },
    links: (selector) => page.locator(selector).evaluateAll((found) => found.filter((link) => link.checkVisibility()).map((link) => link.getAttribute("href"))),
    /** Waits until it is so. */
    until: async (what, isSo, given) => {
      try { await page.waitForFunction(isSo, given, { timeout: 10_000 }) } catch { fail(what) }
    },
    /** What was tried needs nothing of the page's server. */
    stillAsleep: async () => {
      if (kind === "asleep" && (await state()) !== "parked") fail(`the page was woken: ${await state()}`)
    },
    /** A click wakes the page also where only the browser answers it. What was done there stays. */
    woken: async () => { if (kind === "asleep") await page.waitForSelector("html[data-ui-remote=connected]") },
    shot: async (what, of = page, options = {}) => { if (shots && kind === awake) await of.screenshot({ path: join(shots, what + ".png"), ...options }) },
    /** Every element that a program fills has something in it. */
    filled: () => it.until("an element is empty, or an example is missing", () =>
      [...document.querySelectorAll("doc-example-ui, doc-example-ember, doc-showpiece, doc-copy")].every((element) => element.firstElementChild)
      && !document.querySelector(".doc-missing"))
  }
  try {
    await body(it)
  } catch (error) {
    fail(String(error).split("\n").slice(0, 3).join(" "))
  } finally {
    await context.close()
    if (process.env.TIMES) console.log(`${((performance.now() - begun) / 1000).toFixed(1)} s ${name} (${kind})`)
  }
}

const wide   = { width: 1360, height: 900 }
const narrow = { width: 390, height: 780 }
const tasks  = []
const task   = (name, body, { size = wide, of = kinds } = {}) => of.forEach((kind) => tasks.push(() => reader(name, kind, size, body)))
const shares = (count) => Array.from({ length: count }, (_, share) => paths.filter((_, index) => index % count === share))

// 1. Every page by its address: rendered by the server, then brought to life.
for (const share of shares(4)) {
  task("pages", async ({ page, kind, open, at, fail, filled, shot }) => {
    for (const path of share) {
      at(path)
      const served = await (await open(path)).text()
      if (!served.includes("<h1")) fail("the server sent no page")
      if (!(await page.locator("article h1").textContent())) fail("no title")
      const marked = await page.locator(".doc-nav__link.active").count()
      if (marked !== 1) fail(`${marked} navigation links are marked as the page shown`)
      await filled()
      const examples = await page.locator(".doc-live").count()
      if (kind === awake) live += examples
      await shot(nameOf(path), page, { fullPage: true })
    }
  })
  task("narrow pages", async ({ page, open, at, fail, filled, shot }) => {
    for (const path of share) {
      at(`narrow ${path}`)
      await open(path)
      await filled()
      const over = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
      if (over > 1) fail(`the page is ${over}px wider than the screen`)
      await shot("narrow-" + nameOf(path), page, { fullPage: true })
    }
  }, { size: narrow, of: [kinds[0]] })
}

// 2. Every page by a click, in reading order: the router shows it without loading the document again. Each reader goes a
// part of the way.
const stretch = Math.ceil(paths.length / 6)
for (let from = 0; from < paths.length - 1; from += stretch) task("next", async ({ page, open, at, fail, shown, filled }) => {
  await open(paths[from])
  await page.evaluate(() => { window.sameDocument = true })
  for (const path of paths.slice(from + 1, from + stretch + 1)) {
    at(`next ${path}`)
    await page.locator(`.doc-pager__link--next[href="${base + path}"]`).click()
    await shown(path)
    await page.locator(`.doc-nav__link.active[href="${base + path}"]`).waitFor()
    await filled()
    if (!(await page.evaluate(() => window.sameDocument === true))) fail("the document was loaded again")
  }
}, { of: [awake] })

// 2a. A tab leads to its area and is marked there.
task("tabs", async ({ page, open, links, fail, shown }) => {
  await open("/")
  for (const tab of await links(".doc-tabs__tab")) {
    await page.locator(`.doc-tabs__tab[href="${tab}"]`).click()
    await shown(tab.slice(base.length))
    await page.locator(`.doc-tabs__tab.is-current[href="${tab}"]`).waitFor()
    const marked = await links(".doc-tabs__tab.is-current")
    if (marked.length !== 1) fail(`on ${tab} the marked tabs are ${marked}`)
  }
})

// 2b. The navigation shows a guide, and leads out of it to its area and to everything without leaving the page.
task("guide", async ({ page, open, links, fail, shown, until }) => {
  await open("/guides/ui/forms")
  const guide = await links(".doc-nav__link")
  if (guide.some((link) => !link.startsWith(base + "/guides/ui"))) fail("pages of other guides are listed")
  if (guide.length > paths.length / 2) fail(`${guide.length} links are listed`)
  const unfolded = await page.locator(".doc-nav__link").count()
  await page.locator(".doc-nav__group", { hasText: "The basics" }).click()
  await until("a group does not fold", (before) => document.querySelectorAll(".doc-nav__link").length < before, unfolded)
  await page.locator(`.doc-crumbs a[href="${base}/guides/ui"]`).click()
  await shown("/guides/ui")
  await page.locator(`.doc-body a[href="${base}/guides/ui/state"]`).first().click()
  await shown("/guides/ui/state")
  await page.locator(".doc-nav__link.active", { hasText: "State" }).waitFor()
  await page.locator(".doc-nav__back").click()
  await page.locator(".doc-nav__link.is-here", { hasText: "UI" }).waitFor()
  if (!(await links(".doc-nav__link")).includes(base + "/guides/orm")) fail("one step out there are no other guides")
  await until("the way out does not get the focus", () => document.activeElement.matches(".doc-nav__back"))
  await page.locator(".doc-nav__back").click()
  await page.locator(".doc-nav__area-title", { hasText: "Reference" }).waitFor()
  if (!page.url().endsWith("/guides/ui/state")) fail("a step out left the page")
  await page.locator(`.doc-nav__link[href="${base}/guides/ui"]`).click()
  await shown("/guides/ui")
  await page.locator(".doc-nav__heading", { hasText: "UI" }).waitFor()
})

// 2c. The search: the keys open it, choose and follow an answer; Escape closes it and gives the focus back.
task("search", async ({ page, open, links, fail, shown, until, shot }) => {
  await open("/")
  await page.locator(".doc-search-button").focus()
  await page.keyboard.press("Control+k")
  await page.locator(".doc-search__input").waitFor()
  await until("the field does not get the focus", () => document.activeElement.matches(".doc-search__input"))
  await page.keyboard.type("orm transactions")
  await page.locator(".doc-search__hit[href*='transactions']").first().waitFor()
  await shot("search")
  const answers = await links(".doc-search__hit")
  const wanted  = answers.indexOf(base + "/guides/orm#transactions")
  if (wanted < 0) fail(`the answers are ${answers.join(", ")}`)
  for (let step = 0; step < wanted; step++) await page.keyboard.press("ArrowDown")
  await page.keyboard.press("Enter")
  await shown("/guides/orm")
  await until("the dialog stays open", () => !document.querySelector(".doc-search__panel"))
  await until("the heading chosen is not marked", () => document.querySelector(".doc-toc a[aria-current=location]")?.textContent === "Transactions")
  const covered = await page.evaluate(() => document.getElementById("transactions").getBoundingClientRect().top - document.querySelector("header").getBoundingClientRect().bottom)
  if (covered < 0) fail(`the heading jumped to is ${-covered}px below the header`)
  await page.locator(".doc-search-button").click()
  await page.locator(".doc-search__input").fill("xyzzy")
  await page.locator(".doc-search__note").waitFor()
  await page.keyboard.press("Escape")
  await until("the focus is not back on the button", () => document.activeElement.matches(".doc-search-button"))
  await page.keyboard.press("/")
  await page.locator(".doc-search__input").waitFor()
  await page.keyboard.press("Control+k")
  await page.locator(".doc-search__panel").waitFor({ state: "detached" })
})

// 2d. The headings beside the text follow the reader.
task("headings", async ({ page, open, until, stillAsleep }) => {
  await open("/guides/orm")
  const last = await page.locator(".doc-toc a").last().textContent()
  await page.evaluate(() => window.scrollTo({ top: document.documentElement.scrollHeight, behavior: "instant" }))
  await until("the last heading is not marked", (title) => document.querySelector(".doc-toc a[aria-current=location]")?.textContent === title, last)
  await until("the progress is not full", () => document.documentElement.style.getPropertyValue("--doc-progress") === "1.0000")
  await stillAsleep()
})

// 2e. What the document shows of the reader's place stays when its page comes alive.
task("waking", async ({ page, open, until }) => {
  await open("/guides/orm")
  await page.locator(".site-theme-toggle").click()
  const theme = await page.evaluate(() => document.documentElement.getAttribute("data-theme"))
  await page.evaluate(() => window.scrollTo({ top: document.documentElement.scrollHeight, behavior: "instant" }))
  await until("no heading is marked", () => document.querySelector(".doc-toc a[aria-current=location]"))
  await page.keyboard.press("Control+k")
  await page.locator(".doc-search__input").waitFor()
  await page.waitForTimeout(200)
  await until("the heading's mark is gone", () => document.querySelector(".doc-toc a[aria-current=location]"))
  await until("the progress is gone", () => Number(document.documentElement.style.getPropertyValue("--doc-progress")) > .9)
  await until("the theme is gone", (chosen) => document.documentElement.getAttribute("data-theme") === chosen, theme)
  await until("a copy button is gone", () => [...document.querySelectorAll("doc-copy")].every((element) => element.querySelector("button")?.textContent === "Copy"))
}, { of: [kinds[0]] })

// 3. The module map: pointing at a member names what it builds on.
task("module map", async ({ page, open, fail, until, shot, stillAsleep }) => {
  await open("/")
  const legend = page.locator(".doc-map__legend")
  await legend.waitFor()
  const before = await legend.textContent()
  await page.locator(".doc-map__member", { hasText: "JAX-RS" }).first().hover()
  await until("the legend stays", (text) => document.querySelector(".doc-map__legend").textContent !== text, before)
  const after = await legend.textContent()
  if (!after.includes("Reflection")) fail(`the legend says: ${after}`)
  if ((await page.locator(".doc-map__member.is-needed").count()) === 0) fail("nothing is marked as needed")
  await shot("module-map")
  await stillAsleep()
})

// Remote on the same page: what is added in one window is shown in the other, and an empty title is refused.
task("remote", async ({ page, open, fail, shot, woken }) => {
  await open("/")
  const windows = page.locator(".doc-spot__window")
  const add     = windows.first().locator("button")
  await windows.first().locator("form input").fill("Check the page")
  await add.click()
  await windows.last().locator("li", { hasText: "Check the page" }).waitFor()
  await add.click()
  await windows.first().locator(".doc-spot__problem", { hasText: "must not be blank" }).waitFor()
  await woken()
  if ((await windows.last().locator("li").count()) !== 3) fail("the other window does not show three tasks")
  await shot("remote", page.locator(".doc-spot"))
})

// 4. A code block's button copies its code.
task("copy", async ({ page, open, fail, until, stillAsleep }) => {
  await open("/start/quickstart")
  const block = page.locator(".doc-code").first()
  await block.locator(".doc-code__copy").click()
  await until("the button does not say so", () => document.querySelector(".doc-code__copy").textContent === "Copied")
  const copied = await page.evaluate(() => navigator.clipboard.readText())
  if (copied !== (await block.locator("pre").textContent())) fail("the clipboard does not hold the code shown")
  await stillAsleep()
})

// 5. The live examples: a button counts, and an editor writes what is typed into its document.
task("live example", async ({ page, open, fail, until, filled, woken }) => {
  await open("/guides/ui")
  await filled()
  const counter = page.locator(".doc-live").first()
  const before  = await counter.textContent()
  await counter.locator("button:enabled").first().click()
  await until("the counter does not count", (text) => document.querySelector(".doc-live").textContent !== text, before)
  await woken()
  if ((await counter.textContent()) === before) fail("the counter begins again")
  await open("/guides/ui/ember/rich-text")
  const editor = page.locator(".doc-live").first()
  await editor.locator("[contenteditable=true] p").first().click()
  await page.keyboard.press("End")
  await page.keyboard.type(" Typed by the check.")
  await until("the editor does not write what is typed", () => document.querySelector(".doc-live .demo-editor__source").textContent.includes("Typed by the check."))
  await woken()
  if (!(await editor.locator(".demo-editor__source").textContent()).includes("Typed by the check.")) fail("the editor begins again")
})

// 6. A narrow screen: the navigation is a drawer, and the headings unfold above the text.
task("menu", async ({ page, open, fail, shown, until, shot }) => {
  await open("/guides/ui/forms")
  const drawer = page.locator(".doc-sidebar__panel")
  const button = page.locator("[aria-controls=doc-navigation]")
  if (await drawer.isVisible()) fail("the navigation is open before the button is pressed")
  await button.click()
  await until("the focus is not in the navigation", () => document.activeElement.closest(".doc-sidebar__panel"))
  if (!(await drawer.isVisible())) fail("the button does not open the navigation")
  await page.waitForTimeout(300)
  await shot("menu")
  const over = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)
  if (over > 1) fail(`the open menu is ${over}px wider than the screen`)
  await page.keyboard.press("Shift+Tab")
  if (!(await page.evaluate(() => Boolean(document.activeElement.closest(".doc-sidebar__panel"))))) fail("Tab leaves the open navigation")
  await page.keyboard.press("Escape")
  await drawer.waitFor({ state: "hidden" })
  await until("the focus is not back on the button", () => document.activeElement.matches("[aria-controls=doc-navigation]"))
  await button.click()
  await drawer.locator(".doc-nav__link", { hasText: "Calendar" }).click()
  await shown("/guides/ui/calendar")
  await drawer.waitFor({ state: "hidden" })
  await button.click()
  await drawer.waitFor()
  await page.setViewportSize(wide)
  await page.locator("[aria-controls=doc-navigation][aria-expanded=false]").waitFor({ state: "attached" })
  await page.setViewportSize(narrow)
  const headings = page.locator(".doc-toc ul")
  if (await headings.isVisible()) fail("the headings are unfolded before they are asked for")
  await page.locator(".doc-toc__title").click()
  await headings.locator("a").last().click()
  await headings.waitFor({ state: "hidden" })
}, { size: narrow })

// Several readers at once, each in a window of their own.
const lanes = Array.from({ length: Number(process.env.READERS ?? 6) }, async () => {
  for (let next = tasks.shift(); next; next = tasks.shift()) await next()
})
await Promise.all(lanes)
await browser.close()
if (failures.length) {
  failures.forEach((line) => console.error("FAIL " + line))
  process.exit(1)
}
console.log(`check: ${paths.length} pages, ${live} live examples, tabs, navigation, search, headings, theme, module map, Remote, copy and menu passed on ${origin}${base}${isRemote ? ", asleep and alive" : ""}`)
