package com.anjunar.scalaee.docs

import com.anjunar.scalaee.docs.content.DocsCatalog
import com.anjunar.scalaee.docs.ui.{DocPageView, DocsMount}
import com.anjunar.scalaee.ui.router.Route

import scala.concurrent.Future

/** The documentation as an application mounts it: one route per page.
  *
  * {{{
  * val docs   = DocsMount()                                  // or DocsMount("/docs")
  * val router = new Router(DocsSite.routes(docs) ++ ownRoutes, url, config)
  * docsSidebar(docs, DocsPath.of(router, url, config, language), locale, menu) {}
  * }}}
  *
  * A page is shown in the language of its route's locale where `content/<locale>` has it, in English otherwise. An
  * application with routes of its own makes the page's component itself: `new DocPageView(page, docs)`, with the page
  * from `DocsCatalog.page(path, locale)`.
  *
  * The application serves the library's files ([[com.anjunar.scalaee.docs.ui.DocsFiles]]) and links the styles among
  * them, `docs.css`; they read the application's design roles (`--color-canvas`, `--color-interactive`, `--font-code`
  * and the others the file lists).
  */
object DocsSite {

  /** The release of the family the pages describe. */
  def version: String = DocsCatalog.version

  /** The language every page exists in. */
  def defaultLanguage: String = DocsCatalog.DefaultLocale

  /** Every page's path in the application, in reading order: for a sitemap or a static export. */
  def paths(mount: DocsMount = DocsMount()): Vector[String] = DocsCatalog.paths.map(mount.href)

  def routes(mount: DocsMount = DocsMount(), siteName: String = "Scala EE"): Seq[Route] =
    DocsCatalog.paths.map { path =>
      Route.view(mount.href(path)) { context =>
        val locale = context.locale.map(_.code).getOrElse(DocsCatalog.DefaultLocale)
        DocsCatalog.page(path, locale) match {
          case Some(page) => Future.successful(new DocPageView(page, mount, siteName))
          case None       => Future.failed(new NoSuchElementException(s"No page at $path"))
        }
      }
    }
}
