package guides.ui

import scala.scalajs.js.annotation.JSExportTopLevel

// #boot-imports
import com.anjunar.scalaee.ui.browser.UiBrowser
import com.anjunar.scalaee.ui.ssr.UiServer
import org.scalajs.dom
// #boot-imports

object Main:
  // #browser
  /** In the browser: build the tree and mount it. */
  def mount(): Unit =
    UiBrowser.render(dom.document.getElementById("root"))(new Counter)
  // #browser

  // #server
  /** On Node.js: the same tree as HTML, for the browser to hydrate. */
  def html(): String =
    UiServer.renderToString()(new Counter)
  // #server
