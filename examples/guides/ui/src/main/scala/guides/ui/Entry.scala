package guides.ui

// #entry-imports
import com.anjunar.scalaee.ui.browser.UiBrowser
import com.anjunar.scalaee.ui.ssr.UiServer
import org.scalajs.dom

import scala.concurrent.{ExecutionContext, Future}
import scala.scalajs.js
import scala.scalajs.js.JSConverters.*
import scala.scalajs.js.annotation.JSExportTopLevel
// #entry-imports

import guides.ui.demo.{Products, ShopDocument}

// #entry
/** What the bundle exports: one function for the server, one for the browser. */
object Entry:
  private given ExecutionContext = ExecutionContext.global

  @JSExportTopLevel("renderPage")
  def renderPage(url: String): js.Promise[js.Object] =
    val document = new ShopDocument(url, Products())
    UiServer
      // waits for the route's loaders and every fetch
      .renderToStringAsync(UiServer.environment())(document)
      .map { html =>
        js.Dynamic.literal(status = document.status, html = "<!doctype html>" + html)
          .asInstanceOf[js.Object]
      }
      .toJSPromise

  @JSExportTopLevel("bootPage")
  def bootPage(): js.Promise[Unit] =
    val location = dom.window.location
    val url      = location.pathname + location.search + location.hash
    UiBrowser
      .boot(dom.document)(new ShopDocument(url, Products())) { // claims the server's nodes
        Future(dom.window.location.reload())      // only in production, when they do not fit
      }
      .toJSPromise
// #entry
