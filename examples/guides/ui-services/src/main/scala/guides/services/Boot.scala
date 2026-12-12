package guides.services

// #browser-imports
import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.ui.browser.UiBrowser
import com.anjunar.scalaee.ui.cdi.{Cdi, RenderScopes, RootScope}
// #browser-imports
// #server-imports
import com.anjunar.scalaee.cdi.se.SeContainer
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.rest.RenderRequest
import com.anjunar.scalaee.ui.ssr.UiServer
// #server-imports
import org.scalajs.dom

import scala.concurrent.{ExecutionContext, Future}

object Boot:
  // #browser
  /** In the browser: one container, and the page is its one request. */
  def browser(): Unit =
    val container = SeContainerInitializer().initialize()
    RootScope.page(container)
    val page = new TasksPage
    Cdi.provide(container)(using page)
    UiBrowser.render(dom.document.getElementById("app"))(page)
  // #browser

// #server
/** On the server: one container for all renders, and a request for each. */
final class Renders(container: SeContainer):
  private val scopes = new RenderScopes(container)       // made at start-up, outside any request

  def render(origin: String, headers: Seq[(String, String)])(
      page: => AbstractComponent
  ): Future[String] =
    val scope       = scopes.begin()
    val environment = scope.environment(UiServer.environment())
    given ExecutionContext = environment.executionContext
    scope
      .run {
        container.select[RenderRequest].get.begin(origin, headers)
        val root = page
        Cdi.provide(container)(using root)
        UiServer.renderToStringAsync(environment)(root)
      }
      .andThen(_ => scope.close())                        // its request-scoped beans go
// #server
