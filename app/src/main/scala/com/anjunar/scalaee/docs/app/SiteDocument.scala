package com.anjunar.scalaee.docs.app

import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.{lang, lang_=}
import com.anjunar.scalaee.ui.html.Body.body
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Head.head
import com.anjunar.scalaee.ui.html.{DocumentHead, HeadEntry, Html}
import com.anjunar.scalaee.ui.viewport.Viewport.viewport

/** The whole document: the server renders it, the browser hydrates it. Its head is a registry the pages write their
  * title and description into.
  *
  * @param base the path the site is served under: empty at a host's root, `/scala-ee-docs` on a project page
  */
final class SiteDocument(url: String, base: String) extends Html {

  private val documentHead = new DocumentHead
  private val shell        = new SiteShell(url, base)

  def status: Int = shell.status

  override def compose(): Unit = {
    DocumentHead.provide(documentHead)(using this)
    documentHead.bind(
      HeadEntry.charset(),
      HeadEntry.meta("viewport", "width=device-width, initial-scale=1"),
      HeadEntry.title("Scala EE"),
      HeadEntry.meta(SiteDocument.BaseName, base),
      HeadEntry.link("icon", s"$base/favicon.svg", "type" -> "image/svg+xml"),
      HeadEntry.script("theme", s"$base/theme.js"),
      HeadEntry("style:ui", "link", Seq("rel" -> "stylesheet", "href" -> s"$base/ui/index.css")),
      HeadEntry("style:site", "link", Seq("rel" -> "stylesheet", "href" -> s"$base/site.css")),
      HeadEntry("style:docs", "link", Seq("rel" -> "stylesheet", "href" -> s"$base/assets/docs.css")),
      HeadEntry.script("boot", s"$base/boot.js", "type" -> "module")
    )(using this)
    render(this) {
      lang = "en"
      head {}
      body {
        viewport {                                       // windows, menus and messages of the live examples
          classes = "site-viewport"
          child(shell) {}
        }
      }
    }
  }
}

object SiteDocument {

  /** The `<meta>` that tells the browser's program the base path the server rendered with. */
  val BaseName = "docs-base"
}
