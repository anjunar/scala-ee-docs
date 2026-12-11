package com.anjunar.blog.frontend

import com.anjunar.scalaee.ui.browser.{AsyncRenderContext, UiBrowser}
import com.anjunar.scalaee.ui.i18n.I18nRuntime
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.ssr.UiServer
import org.scalajs.dom
import scala.concurrent.{ExecutionContext, Future}
import scala.scalajs.js
import scala.scalajs.js.JSConverters.*
import scala.scalajs.js.annotation.JSExportTopLevel
import scala.util.control.NonFatal

/** The pages' two entries: `renderPage` for the server, which renders a public page to HTML on Node.js, and `boot` for
  * the browser, which hydrates what the server rendered, or renders the page itself where the server sent the shell.
  */
object Main:
  private given ExecutionContext = ExecutionContext.global

  /** The translations of a tree that starts at `url`, in the URL's language; the router switches it later. */
  def i18nFor(url: String): I18nRuntime =
    I18nRuntime.managed(BlogI18n.config, Router.localeOf(url, BlogRoutes.config, BlogI18n.config))

  // #render
  /** Renders the page at `url` with the answers of the API at `apiOrigin`; `publicOrigin` is the site's public address,
    * which the page's links to itself name. Answers `{html, status}`.
    */
  @JSExportTopLevel("renderPage")
  def renderPage(url: String, apiOrigin: String, publicOrigin: String): js.Promise[js.Object] =
    val document = new BlogDocument(url, new BlogApi(Some(apiOrigin)), publicOrigin)
    UiServer
      .renderToStringAsync(UiServer.environment(i18nFor(url)), timeoutMs = 10000)(document)
      .map(html => js.Dynamic.literal(html = "<!doctype html>" + html, status = document.responseStatus))
      .toJSPromise
  // #render

  private var booted: Option[js.Promise[Unit]] = None

  @JSExportTopLevel("boot")
  def boot(): js.Promise[Unit] = booted.getOrElse {
    val result =
      try start().toJSPromise
      catch case NonFatal(error) => Future.failed[Unit](error).toJSPromise
    booted = Some(result)
    result
  }

  private def start(): Future[Unit] =
    val root = dom.document.getElementById("app")
    require(root != null, "The page must contain an element with id='app'")
    val url      = dom.window.location.pathname + dom.window.location.search
    val embedded = Option(dom.document.getElementById("application-state"))
    val actions  = new BlogActions(() => dom.window.location.reload())
    val api      = new BlogApi(None)

    def mountFresh(): Future[Unit] =
      root.textContent = ""
      val async = new AsyncRenderContext()
      try
        UiBrowser.render(root, UiBrowser.environment(i18nFor(url)), Some(async))(
          new BlogPage(api, InitialPageData.live(), actions)
        )
        async.drain()
      catch
        case NonFatal(error) =>
          async.cancel()
          Future.failed(error)

    // #hydrate
    val result = embedded match
      case None => mountFresh() // Account and editorial pages: the server sends the shell.
      case Some(node) =>
        var attempt = Option.empty[UiBrowser.Hydration[BlogPage]]
        val hydrated =
          try
            val initial   = InitialPageData.replay(node.getAttribute("data-state"), url)
            val hydration = UiBrowser.hydrate(root, UiBrowser.environment(i18nFor(url)))(new BlogPage(api, initial, actions))
            attempt = Some(hydration)
            hydration.complete().map(_ => initial.finish())
          catch case NonFatal(error) => Future.failed(error)
        hydrated.recoverWith { case NonFatal(error) =>
          attempt.foreach(_.abandon())
          dom.console.warn("Hydration failed; rebuilding the page.", error.getMessage)
          mountFresh()
        }
    // The snapshot is bootstrap data. Removing it also releases the serialized answer.
    result.andThen { case _ => embedded.foreach(_.remove()) }
    // #hydrate
