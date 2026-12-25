// Scala EE Docs: what every page needs of the browser itself, in elements of its own. A page has them empty beside what
// they serve and says by attributes what it wants of them. So they are at work in a document whose page is not alive, and
// a page is the same whether it runs in the browser or on a server (Scala EE Remote).
//
// The library links this file itself, at the address that `DocsMount.file` says.

const define = (name, type) => { if (!customElements.get(name)) customElements.define(name, type) }

class Aid extends HTMLElement {
  #over = null

  connectedCallback() {
    this.#over?.abort()
    this.#over = new AbortController()
    this.begin(this.#over.signal)
  }

  disconnectedCallback() {
    this.#over?.abort()
    this.#over = null
    this.end()
  }

  /** Whether the element is at work; it has its attributes before that. */
  get isAtWork() { return this.#over !== null }

  begin(_signal) {}
  end() {}
}

/** Scrolls `box`, and nothing around it, until `element` is in its middle, if it is out of sight. */
const bringIntoSight = (element, box) => {
  const [shown, around] = [element.getBoundingClientRect(), box.getBoundingClientRect()]
  if (shown.top >= around.top && shown.bottom <= around.bottom) return
  box.scrollTop += shown.top - around.top - (around.height - shown.height) / 2
}

/** <doc-copy label="Copy" copied="Copied" failed="Failed">: a button that copies the code of the figure around it. Its
  * click is its own: a page that is not alive on its server is not woken by it. */
define("doc-copy", class extends Aid {
  static observedAttributes = ["label", "copied", "failed"]

  #button = null
  #says   = "label"
  #timer  = 0

  begin() {
    if (!this.#button) {
      this.#button = document.createElement("button")
      this.#button.type = "button"
      this.#button.className = "doc-code__copy"
      this.#button.addEventListener("click", (event) => { event.stopPropagation(); this.#copy() })
    }
    this.replaceChildren(this.#button)
    this.#say("label")
  }

  end() { clearTimeout(this.#timer) }

  attributeChangedCallback() { if (this.#button) this.#say(this.#says) }

  async #copy() {
    let says = "copied"
    try {
      await navigator.clipboard.writeText(this.closest("figure").querySelector("pre").textContent)
    } catch {
      says = "failed"
    }
    this.#say(says)
    clearTimeout(this.#timer)
    this.#timer = setTimeout(() => this.#say("label"), says === "copied" ? 2200 : 2600)
  }

  #say(says) {
    this.#says = says
    this.#button.textContent = this.getAttribute(says) ?? ""
    this.#button.classList.toggle("is-copied", says === "copied")
    this.#button.classList.toggle("is-failed", says === "failed")
  }
})

/** <doc-reading>: marks in the article's `.doc-toc` the heading the reader is at with `aria-current`, none above the first
  * one, and keeps `--doc-progress` on <html>, from 0 to 1. */
define("doc-reading", class extends Aid {
  begin(signal) {
    let frame = 0
    const moved = () => { frame ||= requestAnimationFrame(() => { frame = 0; this.#look() }) }
    window.addEventListener("scroll", moved, { signal, passive: true })
    window.addEventListener("resize", moved, { signal })
    // A page that comes alive takes from its document what it has not said itself. It is put back.
    const taken = new MutationObserver(moved)
    taken.observe(document.documentElement, { attributes: true, attributeFilter: ["style"] })
    const list = this.#list()
    if (list) taken.observe(list, { subtree: true, childList: true, attributes: true, attributeFilter: ["aria-current"] })
    signal.addEventListener("abort", () => { cancelAnimationFrame(frame); taken.disconnect() })
    moved()
  }

  end() { this.#progress(0) }

  #list() { return this.closest("article")?.querySelector(".doc-toc") ?? null }

  #progress(value) {
    const [style, text] = [document.documentElement.style, value.toFixed(4)]
    if (style.getPropertyValue("--doc-progress") !== text) style.setProperty("--doc-progress", text)
  }

  #look() {
    const root       = document.documentElement
    const scrollable = root.scrollHeight - window.innerHeight
    this.#progress(scrollable > 180 ? Math.max(0, Math.min(1, window.scrollY / scrollable)) : 0)

    const list    = this.#list()
    const entries = [...list?.querySelectorAll("a[href^='#']") ?? []]
      .map((link) => ({ link, heading: document.getElementById(link.getAttribute("href").slice(1)) }))
      .filter((entry) => entry.heading)
    if (entries.length === 0) return

    const pixels = (value) => parseFloat(value) || 0
    const line   = pixels(getComputedStyle(entries[0].heading).scrollMarginTop) + pixels(getComputedStyle(root).scrollPaddingTop) + 24
    const isEnd  = window.scrollY > 0 && window.scrollY + window.innerHeight >= root.scrollHeight - 2
    const below  = entries.findIndex((entry) => entry.heading.getBoundingClientRect().top > line)
    const at     = isEnd || below < 0 ? entries.at(-1) : entries[below - 1]
    for (const { link } of entries) {
      if (link !== at?.link) link.removeAttribute("aria-current")
      else if (link.getAttribute("aria-current") !== "location") link.setAttribute("aria-current", "location")
    }
    if (at && list.scrollHeight > list.clientHeight + 1) bringIntoSight(at.link, list)
  }
})

/** <doc-focus active="true" within="(max-width: 900px)">: while it is active, the element around it covers the page. Its
  * first element gets the focus, Tab goes round inside it, and what had the focus before gets it back. Tells "leave" when
  * the media query `within`, if there is one, no longer holds. */
define("doc-focus", class extends Aid {
  static observedAttributes = ["active"]

  #isActive = false
  #before   = null

  begin(signal) {
    const within = this.getAttribute("within")
    if (within) {
      const query = window.matchMedia(within)
      const left  = () => { if (!query.matches && this.#isActive) this.dispatchEvent(new CustomEvent("leave", { detail: "" })) }
      query.addEventListener("change", left, { signal })
    }
    window.addEventListener("keydown", (event) => { if (this.#isActive && event.key === "Tab") this.#goRound(event) }, { signal })
    this.#follow()
  }

  end() { this.#release() }

  attributeChangedCallback() { if (this.isAtWork) this.#follow() }

  #follow() {
    if (this.getAttribute("active") !== "true") this.#release()
    else if (!this.#isActive) {
      this.#isActive = true
      this.#before = document.activeElement
      // Once everything that belongs to it is there and shown.
      setTimeout(() => { if (this.#isActive) this.#reachable()[0]?.focus() })
    }
  }

  #release() {
    if (!this.#isActive) return
    this.#isActive = false
    if (this.#before?.isConnected && this.#before.getClientRects().length > 0) this.#before.focus()
    this.#before = null
  }

  #reachable() {
    const wanted = "a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]"
    return [...this.parentElement?.querySelectorAll(wanted) ?? []].filter((found) => found.tabIndex >= 0 && found.getClientRects().length > 0)
  }

  #goRound(event) {
    const elements  = this.#reachable()
    const index     = elements.indexOf(document.activeElement)
    const isLeaving = event.shiftKey ? index <= 0 : index < 0 || index === elements.length - 1
    if (!isLeaving) return
    event.preventDefault()
    elements.at(event.shiftKey ? -1 : 0)?.focus()
  }
})

/** <doc-search-keys>: Ctrl or Cmd with K clicks the button around it, and so does a slash outside of a field while the
  * button's `aria-expanded` is not "true". */
define("doc-search-keys", class extends Aid {
  begin(signal) {
    window.addEventListener("keydown", (event) => {
      const button = this.closest("button")
      if (!button || event.altKey || event.defaultPrevented || !this.#isMeant(event, button)) return
      event.preventDefault()
      button.click()
    }, { signal })
  }

  #isMeant(event, button) {
    if (event.ctrlKey || event.metaKey) return event.key.toLowerCase() === "k"
    const isInField = event.target instanceof Element && (event.target.isContentEditable || event.target.matches("input, textarea, select"))
    return event.key === "/" && !isInField && button.getAttribute("aria-expanded") !== "true"
  }
})

/** <doc-nav-place at="/guides/ui en" steps="0">: keeps the page shown in sight in the navigation around it, whenever `at`
  * changes. When `steps` changes, the reader has stepped to another list, whose first entry gets the focus. */
define("doc-nav-place", class extends Aid {
  static observedAttributes = ["at", "steps"]

  begin() { this.#reveal() }

  attributeChangedCallback(name, before, now) {
    // Once the list is the other one.
    if (this.isAtWork && before !== now) setTimeout(() => { if (this.isAtWork) name === "steps" ? this.#enter() : this.#reveal() })
  }

  #reveal() {
    const link = this.parentElement?.querySelector(".doc-nav__link.active, .doc-nav__link.is-here")
    const box  = this.#box()
    if (link && box) bringIntoSight(link, box)
  }

  #enter() {
    const box = this.#box()
    if (box) box.scrollTop = 0
    this.parentElement?.querySelector(".doc-nav__back, .doc-nav__link")?.focus()
  }

  /** What scrolls around the navigation. */
  #box() {
    let element = this.parentElement
    while (element && element !== document.body) {
      if (element.scrollHeight > element.clientHeight + 1 && getComputedStyle(element).overflowY !== "visible") return element
      element = element.parentElement
    }
    return null
  }
})
