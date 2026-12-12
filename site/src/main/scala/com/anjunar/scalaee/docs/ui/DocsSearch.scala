package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.{DocsCatalog, DocsSearchIndex, SearchHit}
import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.property.{Property, ReadOnlyProperty, computed}
import com.anjunar.scalaee.ui.browser.{DomNodes, Rendering}
import com.anjunar.scalaee.ui.component.UiThread
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Input
import com.anjunar.scalaee.ui.forms.Input.{input, inputType, inputType_=, stringValueProperty}
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaHidden, ariaHidden_=, ariaLabel, ariaLabel_=, autoComplete, autoComplete_=, id, id_=, placeholder, placeholder_=, role, role_=, spellCheck, spellCheck_=, tabIndex, tabIndex_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick, onWindowKeyDown}
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.statement.{dynamic, when}
import org.scalajs.dom

import scala.scalajs.js

/** The search over every page of the documentation: what a site's button and its dialog share. The button belongs
  * into the header, the dialog anywhere above the page; Ctrl+K (or the slash) opens it from wherever the reader is.
  *
  * {{{
  * val search = new DocsSearch(docs, locale)
  * header { child(search.button) {} }
  * child(search.dialog) {}
  * }}}
  *
  * @param locale the reader's language: its pages are searched
  */
final class DocsSearch(val mount: DocsMount, val locale: ReadOnlyProperty[String]) {

  /** Whether the dialog is shown. */
  val open: Property[Boolean] = Property(false)

  /** What the reader typed. */
  val query: Property[String] = Property("")

  /** The answers to what the reader typed, the best first. */
  val hits: ReadOnlyProperty[Vector[SearchHit]] = computed {
    val (asked, language) = (query().trim, locale())
    if (asked.isEmpty || !open()) Vector.empty else DocsSearchIndex.of(language).search(asked)
  }

  def show(): Unit = open.set(true)

  def close(): Unit = {
    open.set(false)
    query.set("")
  }

  /** The button that opens the search, for a header. */
  def button: DocsSearchButton = new DocsSearchButton(this)

  /** The dialog with the field and the answers; it shows nothing until the search is opened. */
  def dialog: DocsSearchDialog = new DocsSearchDialog(this)
}

/** A header's way into the search: it looks like the field it leads to, and names the keys that open it as well. */
final class DocsSearchButton(search: DocsSearch) extends ElementComponent {
  val tagName = "button"

  override def compose(): Unit =
    render(this) {
      classes = "doc-search-button"
      AttributeDsl.setAttribute("type", "button")
      AttributeDsl.setAttribute("aria-haspopup", "dialog")
      AttributeDsl.setAttribute("aria-keyshortcuts", "Control+K")
      ariaLabel = DocsMessages.searchDocumentation
      onClick(_ => search.show())
      span { classes = "doc-search-button__icon"; ariaHidden = true }
      span { classes = "doc-search-button__label"; text(DocsMessages.search) {} }
      tag("kbd") { classes = "doc-search-button__keys"; ariaHidden = true; text("Ctrl K") {} }
    }
}

/** The search itself: a field, and below it the parts of pages that have every word typed, each with where it is and
  * a piece of its text. The arrow keys choose an answer, Enter opens it, Escape closes the dialog.
  */
final class DocsSearchDialog(search: DocsSearch) extends ElementComponent {
  val tagName = "div"

  /** The answer the keys have chosen. */
  private val chosen = Property(0)

  /** What had the focus before the dialog took it. */
  private var before = Option.empty[dom.HTMLElement]

  private def element(selector: String): Option[dom.HTMLElement] =
    DomNodes.option(host).collect { case own: dom.HTMLElement => own }.flatMap(own => Option(own.querySelector(selector))).collect {
      case found: dom.HTMLElement => found
    }

  /** Whether a key was meant for a field the reader is writing in. */
  private def writing(event: dom.KeyboardEvent): Boolean = event.target match {
    case target: dom.HTMLElement =>
      target.isContentEditable || Set("INPUT", "TEXTAREA", "SELECT").contains(target.tagName)
    case _ => false
  }

  override def compose(): Unit = {
    own(search.hits.onChange((_, _) => chosen.set(0)))
    // The dialog takes the focus while it is shown and gives it back; a page chosen in it closes it.
    own(search.open.onChange { (_, shown) =>
      if (Rendering.isBrowser(using this)) {
        if (shown) {
          before = Option(dom.document.activeElement).collect { case focused: dom.HTMLElement => focused }
          UiThread.runLater(element(".doc-search__input").foreach(_.focus()))(using this)
        } else {
          before.filter(_.isConnected).foreach(_.focus())
          before = None
        }
      }
    })
    Router.current(using this).foreach(router => own(router.state.onChange((_, _) => search.close())))

    render(this) {
      classes = "doc-search"
      classIf("is-open", search.open)
      onWindowKeyDown { event =>
        if ((event.ctrlKey || event.metaKey) && !event.altKey && event.key.toLowerCase == "k") {
          event.preventDefault()
          if (search.open.get) search.close() else search.show()
        } else if (event.key == "/" && !search.open.get && !writing(event) && !event.ctrlKey && !event.metaKey && !event.altKey) {
          event.preventDefault()
          search.show()
        } else if (event.key == "Escape" && search.open.get) search.close()
      }
      when(search.open) {
        div {
          classes = "doc-search__scrim"
          onClick(_ => search.close())
        }
        div {
          classes = "doc-search__panel"
          role = "dialog"
          AttributeDsl.setAttribute("aria-modal", "true")
          ariaLabel = DocsMessages.searchDocumentation
          on("keydown") { event =>
            element(".doc-search__panel").foreach(Focus.keepIn(_, event.raw.asInstanceOf[dom.KeyboardEvent]))
          }
          div {
            classes = "doc-search__field"
            span { classes = "doc-search__icon"; ariaHidden = true }
            input("q", standalone = true) {
              inputType = "search"
              classes = "doc-search__input"
              role = "combobox"
              placeholder = DocsMessages.searchDocumentation
              ariaLabel = DocsMessages.searchDocumentation
              autoComplete = "off"
              spellCheck = false
              AttributeDsl.setAttribute("aria-controls", "doc-search-results")
              AttributeDsl.setAttribute("aria-expanded", "true")
              AttributeDsl.setAttribute("aria-activedescendant", chosen.map(index => s"doc-search-hit-$index"))
              summon[Input].own(stringValueProperty.bindBidirectional(search.query))
              on("keydown") { event =>
                val key   = event.raw.asInstanceOf[dom.KeyboardEvent].key
                val found = search.hits.get
                def choose(index: Int): Unit = {
                  event.preventDefault()
                  chosen.set(math.max(0, math.min(found.size - 1, index)))
                  val row = s"#doc-search-hit-${chosen.get}"
                  UiThread.runLater(element(row).foreach(_.asInstanceOf[js.Dynamic].scrollIntoView(js.Dynamic.literal(block = "nearest"))))(using this)
                }
                key match {
                  case "ArrowDown" => choose(chosen.get + 1)
                  case "ArrowUp"   => choose(chosen.get - 1)
                  case "Enter" =>
                    found.lift(chosen.get).foreach { hit =>
                      event.preventDefault()
                      val fragment = if (hit.entry.anchor.isEmpty) "" else s"#${hit.entry.anchor}"
                      Router.current(using this).foreach(_.navigate(search.mount.href(hit.entry.page.path) + fragment))
                      // The page already shown changes no route: the dialog closes by itself then.
                      UiThread.runLater(search.close())(using this)
                    }
                  case _ => ()
                }
              }
            }
            button("Esc") {
              buttonType("button")
              classes = "doc-search__close"
              ariaLabel = DocsMessages.closeSearch
              onClick(_ => search.close())
            }
          }
          dynamic(computed { (search.query().trim, search.hits(), search.locale()) }) { (asked, found, language) =>
            if (found.isEmpty)
              paragraph {
                classes = "doc-search__note"
                role = "status"
                text(if (asked.isEmpty) DocsMessages.searchHint else DocsMessages.searchNothing) {}
              }
            else
              div {
                classes = "doc-search__results"
                id = "doc-search-results"
                role = "listbox"
                ariaLabel = DocsMessages.searchResults
                found.zipWithIndex.foreach { (hit, index) =>
                  val entry    = hit.entry
                  val fragment = if (entry.anchor.isEmpty) "" else s"#${entry.anchor}"
                  val place    = DocsCatalog.place(entry.page.path, language)
                  val trail    = place.toVector.flatMap(found => found.section.title +: found.way.map(_.label)).filter(_.nonEmpty)
                  routerLink(search.mount.href(entry.page.path) + fragment, activeClass = "is-within") {
                    classes = if (entry.anchor.isEmpty) "doc-search__hit" else "doc-search__hit doc-search__hit--section"
                    id = s"doc-search-hit-$index"
                    role = "option"
                    tabIndex = -1                      // the field keeps the focus, the keys choose
                    classIf("is-chosen", chosen.map(_ == index))
                    AttributeDsl.setAttribute("aria-selected", chosen.map(current => (current == index).toString))
                    on("pointermove") { _ => if (chosen.get != index) chosen.set(index) }
                    // Closed once the click is through: at once, the link would be gone before it has led anywhere.
                    onClick(_ => UiThread.runLater(search.close())(using this))
                    span {
                      classes = "doc-search__title"
                      text(entry.page.title) {}
                      if (entry.heading.nonEmpty) span { classes = "doc-search__heading"; text(entry.heading) {} }
                    }
                    if (trail.nonEmpty) span { classes = "doc-search__trail"; text(trail.mkString(" › ")) {} }
                    if (hit.excerpt.nonEmpty)
                      span {
                        classes = "doc-search__text"
                        hit.excerpt.foreach { (piece, marked) =>
                          if (marked) tag("mark") { text(piece) {} } else text(piece) {}
                        }
                      }
                  }
                }
              }
          }
          paragraph {
            classes = "doc-search__keys"
            ariaHidden = true
            tag("kbd") { text("↑") {} }
            tag("kbd") { text("↓") {} }
            span { text(DocsMessages.searchMove) {} }
            tag("kbd") { text("Enter") {} }
            span { text(DocsMessages.searchOpen) {} }
            tag("kbd") { text("Esc") {} }
            span { text(DocsMessages.searchClose) {} }
          }
        }
      }
    }
  }
}
