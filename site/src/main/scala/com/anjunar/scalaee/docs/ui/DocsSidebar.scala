package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.property.{Property, ReadOnlyProperty, Subscription}
import com.anjunar.scalaee.ui.browser.{DomNodes, Rendering}
import com.anjunar.scalaee.ui.component.{AbstractComponent, UiThread}
import com.anjunar.scalaee.ui.dsl.DslLayer
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render, renderInto}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, id, id_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.{Div, ElementComponent}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.EventDsl.{onClick, onWindowKeyDown}
import org.scalajs.dom

import scala.compiletime.uninitialized
import scala.scalajs.js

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
  private var before     = Option.empty[dom.HTMLElement]

  private[ui] def slot: Div = panel

  private def panelElement: Option[dom.HTMLElement] =
    DomNodes.option(panel.host).collect { case element: dom.HTMLElement => element }

  override def compose(): Unit = {
    own(currentPath.onChange((_, _) => open.set(false)))
    render(this) {
      classes = "doc-sidebar"
      classIf("is-open", open)
      onWindowKeyDown { event =>
        if (open.get) {
          if (event.key == "Escape") open.set(false)
          else panelElement.foreach(Focus.keepIn(_, event))
        }
      }
      div {
        classes = "doc-sidebar__scrim"
        onClick(_ => open.set(false))
      }
      panel = div {
        classes = "doc-sidebar__panel"
        id = DocsSidebar.Id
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

  override def afterCompose(): Unit =
    if (Rendering.isBrowser(using this)) {
      // The drawer takes the focus while it covers the page, and gives it back to what had it.
      own(open.onChange { (_, shown) =>
        if (shown) {
          before = Option(dom.document.activeElement).collect { case focused: dom.HTMLElement => focused }
          UiThread.runLater(panelElement.flatMap(Focus.reachable(_).headOption).foreach(_.focus()))(using this)
        } else {
          before.filter(element => element.isConnected && element.getClientRects().length > 0).foreach(_.focus())
          before = None
        }
      })
      val narrow                               = dom.window.matchMedia(DocsSidebar.Narrow)
      val widened: js.Function1[dom.Event, Unit] = _ => if (!narrow.matches) open.set(false)
      narrow.asInstanceOf[dom.EventTarget].addEventListener("change", widened)
      own(Subscription.onClose(narrow.asInstanceOf[dom.EventTarget].removeEventListener("change", widened)))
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
