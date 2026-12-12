package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.DocsCatalog
import com.anjunar.scalaee.property.ReadOnlyProperty
import com.anjunar.scalaee.ui.browser.{DomNodes, Rendering}
import com.anjunar.scalaee.ui.component.UiThread
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, setAttribute}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.statement.dynamic
import org.scalajs.dom

import scala.annotation.tailrec

/** The documentation's pages by section, in reading order, for a sidebar. The page shown is marked, and so is the
  * section it belongs to; the labels are the reader's language's where it has the page.
  *
  * @param currentPath the application's current path, as its router has it
  * @param locale      the reader's language
  * @param chosen      called when a page is chosen, for an application that closes a menu then
  */
final class DocsNavigation(
    mount: DocsMount,
    currentPath: ReadOnlyProperty[String],
    locale: ReadOnlyProperty[String],
    chosen: () => Unit = () => ()
) extends ElementComponent {
  val tagName = "nav"

  override def afterCompose(): Unit =
    if (Rendering.isBrowser(using this)) {
      Rendering.afterHydration(reveal())(using this)
      own(currentPath.onChange((_, _) => UiThread.runLater(reveal())(using this)))
    }

  /** Scrolls the box around the navigation, and nothing else, so that the page shown is in sight in it. */
  private def reveal(): Unit =
    for {
      nav  <- DomNodes.option(host).collect { case element: dom.HTMLElement => element }
      link <- Option(nav.querySelector(".doc-nav__link.active")).collect { case element: dom.HTMLElement => element }
      box  <- scrollBox(nav)
    } {
      val (shown, around) = (link.getBoundingClientRect(), box.getBoundingClientRect())
      if (shown.top < around.top || shown.bottom > around.bottom)
        box.scrollTop += shown.top - around.top - (around.height - shown.height) / 2
    }

  @tailrec private def scrollBox(element: dom.HTMLElement): Option[dom.HTMLElement] =
    if (element == null || (element eq dom.document.body)) None
    else if (element.scrollHeight > element.clientHeight + 1 && dom.window.getComputedStyle(element).overflowY != "visible") Some(element)
    else scrollBox(element.parentElement.asInstanceOf[dom.HTMLElement])

  override def compose(): Unit =
    render(this) {
      classes = "doc-nav"
      ariaLabel = DocsMessages.documentation
      val shown = currentPath.map(path => mount.pageOf(path).getOrElse(""))
      dynamic(locale) { language =>
        DocsCatalog.sections(language).foreach { section =>
          div {
            classes = "doc-nav__section"
            classIf("is-current", shown.map(section.paths.contains))
            if (section.title.nonEmpty) span { classes = "doc-nav__title"; text(section.title) {} }
            section.paths.flatMap(DocsCatalog.page(_, language)).foreach { page =>
              routerLink(mount.href(page.path), activeClass = "is-within") {
                classes = "doc-nav__link"
                classIf("active", shown.map(_ == page.path))
                onClick(_ => chosen())
                text(page.label) {}
              }
            }
          }
        }
      }
    }
}

object DocsNavigation {

  /** The navigation of the tree's router and language. */
  def of(mount: DocsMount, router: Router, locale: ReadOnlyProperty[String], chosen: () => Unit = () => ()): DocsNavigation =
    new DocsNavigation(mount, router.state.map(_.path), locale, chosen)
}
