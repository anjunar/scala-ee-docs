package com.anjunar.scalaee.docs.app

import com.anjunar.scalaee.docs.DocsSite
import com.anjunar.scalaee.ui.browser.{AsyncRenderContext, UiBrowser}
import com.anjunar.scalaee.ui.ssr.UiServer
import org.scalajs.dom

import scala.concurrent.{ExecutionContext, Future}
import scala.scalajs.js
import scala.scalajs.js.JSConverters.*
import scala.scalajs.js.annotation.JSExportTopLevel
import scala.util.control.NonFatal

/** The site's entries, one module for both sides: `renderPage` for Node.js, which renders a page to HTML (the
  * development server and the static export of `tools/`), and `boot` for the browser, which hydrates that HTML.
  */
object Main {
  private given ExecutionContext = ExecutionContext.global

  /** Every page's path, in reading order: what the static export renders. */
  @JSExportTopLevel("paths")
  def paths(): js.Array[String] = DocsSite.paths().toJSArray

  /** Renders the page at `url` for a site served under `base`. Answers `{html, status}`. */
  @JSExportTopLevel("renderPage")
  def renderPage(url: String, base: String): js.Promise[js.Object] = {
    val document = new SiteDocument(url, base, SiteDocument.inBrowser(base))
    UiServer
      .renderToStringAsync(UiServer.environment())(document)
      .map(html => js.Dynamic.literal(html = "<!doctype html>" + html, status = document.status): js.Object)
      .toJSPromise
  }

  @JSExportTopLevel("boot")
  def boot(): js.Promise[Unit] = {
    val location = dom.window.location
    val url      = s"${location.pathname}${location.search}${location.hash}"
    val base = Option(dom.document.querySelector(s"meta[name='${SiteDocument.BaseName}']"))
      .flatMap(node => Option(node.getAttribute("content")))
      .getOrElse("")
    UiBrowser
      .boot(dom.document, UiBrowser.environment())(new SiteDocument(url, base, SiteDocument.inBrowser(base)))(renderOnClient(url, base))
      .toJSPromise
  }

  /** Where hydration failed: the page built anew in the browser. */
  private def renderOnClient(url: String, base: String): Future[Unit] = {
    val body = dom.document.body
    while (body.firstChild != null) body.removeChild(body.firstChild)
    val root = dom.document.createElement("div")
    body.appendChild(root)
    val async = new AsyncRenderContext()
    try {
      UiBrowser.render(root, UiBrowser.environment(), Some(async))(new SiteShell(url, base))
      async.drain()
    } catch {
      case NonFatal(error) =>
        async.cancel()
        Future.failed(error)
    }
  }
}
