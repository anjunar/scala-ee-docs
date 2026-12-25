package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.property.{Property, ReadOnlyProperty}
import com.anjunar.scalaee.ui.browser.{EventRule, Keys}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render, renderInto}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, id, id_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.{Div, ElementComponent}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.EventDsl.{onClick, onWindow}

import scala.compiletime.uninitialized

/** The place of the navigation: a column beside the page, and on a narrow screen a drawer that slides over it while
  * `open` holds true. The application's menu button sets `open` and names the drawer with `DocsSidebar.Id`; a page
  * chosen, a click beside the drawer, Escape and a wider window close it.
  *
  * {{{
  * val menu = Property(false)
  * val path = DocsPath.of(router, url, config, language)
  * docsSidebar(docs, path, locale, menu) {
  *   sidebarMore { … }                        // below the navigation: the account, a choice of the design
  * }
  * }}}
  */
final class DocsSidebar(
    mount: DocsMount,
    currentPath: ReadOnlyProperty[String],
    locale: ReadOnlyProperty[String],
    open: Property[Boolean]
) extends ElementComponent {
  val tagName = "div"

  private var panel: Div = uninitialized

  private[ui] def slot: Div = panel

  override def compose(): Unit = {
    BrowserAids.load(mount)(using this)
    own(currentPath.onChange((_, _) => open.set(false)))
    render(this) {
      classes = "doc-sidebar"
      classIf("is-open", open)
      onWindow("keydown", open.map(if (_) Keys("Escape") else EventRule.never))(_ => open.set(false))
      div {
        classes = "doc-sidebar__scrim"
        onClick(_ => open.set(false))
      }
      panel = div {
        classes = "doc-sidebar__panel"
        id = DocsSidebar.Id
        BrowserAids.focus(open, DocsSidebar.Narrow)(open.set(false)) // while the drawer covers the page
        button("") {
          buttonType("button")
          classes = "doc-sidebar__close"
          ariaLabel = DocsMessages.closeNavigation
          onClick(_ => open.set(false))
        }
        child(new DocsNavigation(mount, currentPath, locale, () => open.set(false))) {}
      }
    }
  }
}

object DocsSidebar {

  /** The id of the navigation's box, for the `aria-controls` of the application's menu button. */
  val Id = "doc-navigation"

  /** Where the stylesheet turns the column into a drawer. */
  private val Narrow = "(max-width: 900px)"

  def docsSidebar(
      mount: DocsMount,
      currentPath: ReadOnlyProperty[String],
      locale: ReadOnlyProperty[String],
      open: Property[Boolean]
  )(body: DocsSidebar ?=> Unit)(using AbstractComponent): DocsSidebar =
    DslLayer.child(new DocsSidebar(mount, currentPath, locale, open))(body)

  /** What stands below the navigation, in the same box. */
  def sidebarMore(body: Div ?=> Unit)(using sidebar: DocsSidebar): Unit = renderInto(sidebar.slot)(body)
}
