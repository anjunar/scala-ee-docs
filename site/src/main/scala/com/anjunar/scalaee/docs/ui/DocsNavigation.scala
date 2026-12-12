package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.{DocNode, DocPlace, DocScope, DocsCatalog}
import com.anjunar.scalaee.property.{Property, ReadOnlyProperty, computed}
import com.anjunar.scalaee.ui.browser.{DomNodes, Rendering}
import com.anjunar.scalaee.ui.component.{AbstractComponent, UiThread}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaExpanded, ariaExpanded_=, ariaLabel, ariaLabel_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.statement.{dynamic, when}
import org.scalajs.dom

import scala.annotation.tailrec

/** The documentation's navigation beside a page. It shows one thing at a time, so that it stays short however many
  * pages there are: inside a guide the pages of that guide, in their groups; on a page outside of every guide the
  * entries of its area; on the start page every area with its entries. A button at its top leads one step out, to the
  * guide's area and from there to everything, without leaving the page; choosing a page leads in again.
  *
  * A group's label folds its pages, and a page with pages below it opens when the reader is inside it. The page shown
  * is marked, and the labels are the reader's language's where it has the page.
  *
  * @param currentPath the application's current path ([[DocsPath]])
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

  /** The page shown, as the documentation names it; empty for a path outside of it. */
  private val shown: ReadOnlyProperty[String] = currentPath.map(path => mount.pageOf(path).getOrElse(""))

  /** What is listed: the place of the page shown, until the reader steps out of it. */
  private val scope = Property(DocsCatalog.scopeOf(shown.get, locale.get))

  /** The entries the reader folded or unfolded by hand, by their key. */
  private val folds = Property(Map.empty[String, Boolean])

  override def afterCompose(): Unit =
    if (Rendering.isBrowser(using this)) Rendering.afterHydration(reveal())(using this)

  /** Scrolls the box around the navigation, and nothing else, so that the page shown is in sight in it. */
  private def reveal(): Unit =
    for {
      nav  <- DomNodes.option(host).collect { case element: dom.HTMLElement => element }
      link <- Option(nav.querySelector(".doc-nav__link.active, .doc-nav__link.is-here")).collect { case element: dom.HTMLElement => element }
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

  /** After a step out or in by the reader's hand, the focus is in the list that replaced the one it was in. */
  private def refocus(): Unit =
    if (Rendering.isBrowser(using this))
      UiThread.runLater {
        for {
          nav   <- DomNodes.option(host).collect { case element: dom.HTMLElement => element }
          first <- Option(nav.querySelector(".doc-nav__back, .doc-nav__link")).collect { case element: dom.HTMLElement => element }
        } {
          scrollBox(nav).foreach(_.scrollTop = 0)
          first.focus()
        }
      }(using this)

  override def compose(): Unit = {
    // A new page or language: its own scope again, and no fold by hand hides it.
    def follow(): Unit = {
      val (path, language) = (shown.get, locale.get)
      scope.set(DocsCatalog.scopeOf(path, language))
      val above = DocsCatalog.place(path, language).map(_.keys).getOrElse(Vector.empty)
      if (above.exists(folds.get.get(_).contains(false))) folds.set(folds.get -- above)
      if (Rendering.isBrowser(using this)) UiThread.runLater(reveal())(using this)
    }
    own(shown.onChange((_, _) => follow()))
    own(locale.onChange((_, _) => follow()))

    render(this) {
      classes = "doc-nav"
      ariaLabel = DocsMessages.documentation
      dynamic(computed { (locale(), scope()) }) { (language, listed) =>
        val sections = DocsCatalog.sections(language)

        /** Whether the entry with this key is open: as the reader left it, else as `otherwise` says. */
        def open(key: String, otherwise: ReadOnlyProperty[Boolean]): ReadOnlyProperty[Boolean] =
          computed { folds().getOrElse(key, otherwise()) }

        // The page already shown, chosen in a list one step out: nothing navigates then, so the list goes back in by
        // itself, once the click is through. (A page that is not shown navigates, and `follow` sets its scope.)
        def enter(path: String): Unit =
          if (shown.get == path) UiThread.runLater(scope.set(DocsCatalog.scopeOf(path, language)))(using this)

        // The one place where this tree leaves the lines of `compose`: entries hold entries to any depth, so a list's
        // items are written by a function that calls itself. `folded` says whether a page with pages below it shows
        // them in place, folded (inside a guide), or stands for its guide as one line (in an area's list).
        def entries(nodes: Vector[DocNode], parent: String, folded: Boolean)(using AbstractComponent): Unit =
          nodes.foreach { node =>
            val key = DocPlace.key(parent, node)
            node.path match {
              case None =>
                val isOpen = open(key, Property(true))
                li {
                  classes = "doc-nav__item doc-nav__item--group"
                  button(node.label) {
                    buttonType("button")
                    classes = "doc-nav__group"
                    ariaExpanded = isOpen
                    onClick(_ => folds.set(folds.get.updated(key, !isOpen.get)))
                  }
                  when(isOpen) {
                    ul {
                      classes = "doc-nav__list"
                      entries(node.children, key, folded)
                    }
                  }
                }
              case Some(path) if node.children.nonEmpty && folded =>
                val isOpen = open(key, shown.map(node.paths.contains))
                li {
                  classes = "doc-nav__item doc-nav__item--branch"
                  div {
                    classes = "doc-nav__row"
                    routerLink(mount.href(path), activeClass = "is-within") {
                      classes = "doc-nav__link"
                      classIf("active", shown.map(_ == path))
                      AttributeDsl.setAttribute("aria-current", shown.map(current => if (current == path) "page" else "false"))
                      onClick(_ => chosen())
                      text(node.label) {}
                    }
                    button("") {
                      buttonType("button")
                      classes = "doc-nav__toggle"
                      ariaLabel = node.label
                      ariaExpanded = isOpen
                      onClick(_ => folds.set(folds.get.updated(key, !isOpen.get)))
                    }
                  }
                  when(isOpen) {
                    ul {
                      classes = "doc-nav__list"
                      entries(node.children, key, folded)
                    }
                  }
                }
              case Some(path) =>
                li {
                  classes = "doc-nav__item"
                  routerLink(mount.href(path), activeClass = "is-within") {
                    classes = if (node.children.nonEmpty) "doc-nav__link doc-nav__link--book" else "doc-nav__link"
                    classIf("active", shown.map(_ == path))
                    // The guide the reader stepped out of, while its page is still shown.
                    classIf("is-here", shown.map(current => current != path && node.paths.contains(current)))
                    AttributeDsl.setAttribute("aria-current", shown.map(current => if (current == path) "page" else "false"))
                    onClick { _ =>
                      enter(path)
                      chosen()
                    }
                    text(node.label) {}
                  }
                }
            }
          }

        DocsCatalog.parentOf(listed, language).foreach { outer =>
          val name = outer match {
            case DocScope.Area(area) => Property(sections(area).title)
            case _                   => environment.i18n.text(DocsMessages.allDocumentation)
          }
          button(name) {
            buttonType("button")
            classes = "doc-nav__back"
            onClick { _ =>
              scope.set(outer)
              refocus()
            }
          }
        }
        listed match {
          case DocScope.Root =>
            sections.zipWithIndex.foreach { (section, area) =>
              div {
                classes = "doc-nav__area"
                section.paths.headOption.filter(_ => section.title.nonEmpty).foreach { first =>
                  routerLink(mount.href(first), activeClass = "is-within") {
                    classes = "doc-nav__area-title"
                    onClick { _ =>
                      enter(first)
                      chosen()
                    }
                    text(section.title) {}
                  }
                }
                ul {
                  classes = "doc-nav__list"
                  entries(section.nodes, DocPlace.areaKey(area), folded = false)
                }
              }
            }
          case DocScope.Area(area) =>
            paragraph { classes = "doc-nav__heading"; text(sections(area).title) {} }
            ul {
              classes = "doc-nav__list"
              entries(sections(area).nodes, DocPlace.areaKey(area), folded = false)
            }
          case DocScope.Book(_, book) =>
            DocsCatalog.place(book, language).foreach { place =>
              paragraph { classes = "doc-nav__heading"; text(place.node.label) {} }
              ul {
                classes = "doc-nav__list"
                li {
                  classes = "doc-nav__item"
                  routerLink(mount.href(book), activeClass = "is-within") {
                    classes = "doc-nav__link"
                    classIf("active", shown.map(_ == book))
                    AttributeDsl.setAttribute("aria-current", shown.map(current => if (current == book) "page" else "false"))
                    onClick(_ => chosen())
                    text(DocsMessages.overview) {}
                  }
                }
                entries(place.node.children, book, folded = true)
              }
            }
        }
      }
    }
  }
}
