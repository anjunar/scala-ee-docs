package com.example.tasks

import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}
import com.anjunar.scalaee.http.ResourceManager
import com.anjunar.scalaee.orm.Database
import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.servlet.annotation.WebServlet
import com.anjunar.scalaee.servlet.cdi.DeploymentCustomizer
import com.anjunar.scalaee.servlet.http.{HttpServlet, HttpServletRequest, HttpServletResponse}
// #ui-imports
import com.anjunar.scalaee.ui.remote.{RemoteClient, RemoteEndpoint, RemoteUi}
// #ui-imports
import com.anjunar.scalaee.ui.ssr.UiServer
import com.anjunar.scalaee.websocket.ServerEndpoint
import com.anjunar.scalaee.websocket.container.WebSocketDeploymentInfo

import scala.concurrent.{Await, ExecutionContext}
import scala.concurrent.duration.*

// #ui
/** The pages that are open, one for each browser window. */
@Singleton
class Ui(database: Database):
  val pages = new RemoteUi(visit => new Document(visit.url, database)(using visit.environment.executionContext))

/** Where the windows are connected to their pages. */
@ServerEndpoint("/ui")
class UiEndpoint(ui: Ui) extends RemoteEndpoint(ui.pages)

@Singleton
class Deployment:
  @Produces
  def deployment: DeploymentCustomizer = info =>
    WebSocketDeploymentInfo().addEndpoint(Reflection.of[UiEndpoint]).install(info.setResourceManager(Site.files))
// #ui

// #site
/** Every address: the file of that name in `public/`, the program that shows the pages, or a page's first answer. */
@WebServlet(urlPatterns = Array("/"))
class Site(database: Database) extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    val path = request.requestURI
    if path == s"/${RemoteClient.fileName}" then
      response.contentType = "text/javascript; charset=utf-8"
      // The name changes with the program.
      response.setHeader("Cache-Control", "public, max-age=31536000, immutable")
      response.writer.write(RemoteClient.source)
    else if Site.files.getResource(path).exists(!_.isDirectory) then
      request.servletContext.getNamedDispatcher("default").get.forward(request, response)
    else
      val environment        = UiServer.environment()
      given ExecutionContext = environment.executionContext
      val document           = new Document(path + request.queryString.fold("")("?" + _), database)
      val html               = Await.result(UiServer.renderToStringAsync(environment)(document), 15.seconds)
      response.status = document.status
      response.contentType = "text/html; charset=utf-8"
      response.setHeader("Cache-Control", "no-cache")
      response.writer.write("<!doctype html>" + html)
// #site

object Site:
  val files: ResourceManager = ResourceManager.directory("public")
