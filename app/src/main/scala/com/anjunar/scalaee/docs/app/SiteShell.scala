package com.anjunar.scalaee.docs.app

import com.anjunar.scalaee.docs.DocsSite
import com.anjunar.scalaee.docs.ui.DocsSections.docsSections
import com.anjunar.scalaee.docs.ui.DocsSidebar.docsSidebar
import com.anjunar.scalaee.docs.ui.{DocsMount, DocsPath, DocsSearch, DocsSidebar}
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Anchor.{anchor, href, href_=, rel, rel_=, target, target_=}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaControls, ariaControls_=, ariaExpanded, ariaExpanded_=, ariaHidden, ariaHidden_=, ariaLabel, ariaLabel_=, id, id_=, tabIndex, tabIndex_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.{DocumentHead, ElementComponent, HeadEntry}
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Footer.footer
import com.anjunar.scalaee.ui.html.Header.header
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Main.main
import com.anjunar.scalaee.ui.html.Nav.nav
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.router.{Route, RouteFailure, Router, RouterConfig}

import scala.concurrent.{ExecutionContext, Future}

/** The site around the pages: a header with the family's name and release, the search and the areas as tabs, the
  * navigation beside the page, a footer. On a narrow screen the navigation is a drawer the header's button opens.
  */
final class SiteShell(url: String, base: String) extends ElementComponent {
  val tagName = "div"

  private given ExecutionContext = ExecutionContext.global

  private val mount  = DocsMount(assets = s"$base/assets")
  private val routes = DocsSite.routes(mount) :+ Route.error("/404", 404) { _ => Future.successful(new NotFoundPage) }
  private val router = new Router(routes, url, SiteShell.config(base))
  private val menu   = Property(false)
  private val locale = Property(DocsSite.defaultLanguage)
  private val path   = DocsPath.of(router, url, SiteShell.config(base), locale.get)
  private val search = new DocsSearch(mount, locale)

  /** The HTTP status of the page shown: 404 for a path no page has. */
  def status: Int = router.responseStatus.get

  override def compose(): Unit = {
    Router.provide(router)(using this)
    render(this) {
      classes = "site"
      anchor() {
        classes = "site-skip"
        href = "#content"
        text("Skip to content") {}
      }
      header {
        classes = "site-header"
        button("") {
          buttonType("button")
          classes = "site-menu-toggle"
          ariaLabel = "Navigation"
          ariaControls = DocsSidebar.Id
          ariaExpanded = menu
          onClick(_ => menu.set(!menu.get))
          span { classes = "site-menu-toggle__icon"; ariaHidden = true }
        }
        routerLink("/", activeClass = "is-home") {
          classes = "site-brand"
          text("Scala EE") {}
          span { classes = "site-brand__suffix"; text("Docs") {} }
        }
        span { classes = "site-version"; text(DocsSite.version) {} }
        child(search.button) {}
        nav {
          classes = "site-links"
          ariaLabel = "Elsewhere"
          anchor() {
            href = SiteShell.Repositories
            target = "_blank"
            rel = "noopener noreferrer"
            text("GitHub") {}
          }
        }
        docsSections(mount, path, locale)
      }
      div {
        classes = "site-layout"
        docsSidebar(mount, path, locale, menu) {}
        main {
          classes = "site-main"
          id = "content"
          tabIndex = -1
          child(router) {}
        }
      }
      footer {
        classes = "site-footer"
        span { text(s"Scala EE ${DocsSite.version}. MIT licence.") {} }
        span { text("This site is built with Scala EE UI.") {} }
      }
      child(search.dialog) {}
    }
  }
}

object SiteShell {
  val Repositories = "https://github.com/anjunar"

  def config(base: String): RouterConfig = RouterConfig(
    basePath = base,
    onFailure = {
      case _: RouteFailure.NotMatched => Some("/404")
      case _: RouteFailure.LoadFailed => Some("/404")
    },
    renderErrorsOnServer = true
  )
}

/** What a path without a page shows. */
final class NotFoundPage extends ElementComponent {
  val tagName = "article"

  override def compose(): Unit = {
    DocumentHead.current(using this).foreach { head =>
      head.bind(HeadEntry.title("Page not found · Scala EE"), HeadEntry.meta("robots", "noindex"))(using this)
    }
    render(this) {
      classes = "doc-page"
      heading(1) { text("Page not found") {} }
      paragraph { text("No page of the documentation has this address.") {} }
      paragraph { routerLink("/", activeClass = "is-home") { text("To the start page") {} } }
    }
  }
}
