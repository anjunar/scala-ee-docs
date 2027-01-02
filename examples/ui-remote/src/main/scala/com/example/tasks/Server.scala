package com.example.tasks

import com.anjunar.scalaee.annotation.Priority
import com.anjunar.scalaee.cdi.event.{Observes, Shutdown}
import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}
import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.http.ResourceManager
import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.json.mapper.spi.AccessControl
import com.anjunar.scalaee.orm.json.OrmJson
import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.servlet.annotation.WebServlet
import com.anjunar.scalaee.servlet.cdi.{DeploymentCustomizer, ServerStartup, ServletCdiExtension}
import com.anjunar.scalaee.servlet.http.{HttpServlet, HttpServletRequest, HttpServletResponse}
import com.anjunar.scalaee.ui.remote.forms.RemoteForms
import com.anjunar.scalaee.ui.remote.{EncryptedStates, RemoteClient, RemoteEndpoint, RemoteSettings, RemoteStates, RemoteUi}
import com.anjunar.scalaee.ui.ssr.UiServer
import com.anjunar.scalaee.websocket.ServerEndpoint
import com.anjunar.scalaee.websocket.container.WebSocketDeploymentInfo

import java.nio.file.Path
import scala.concurrent.Await
import scala.concurrent.duration.DurationInt

// #pages
/** The pages that are open, and the first answer of each. */
@Singleton
class OpenPages(tasks: Tasks):
  val ui: RemoteUi = OpenPages.of(tasks, EncryptedStates.in(Path.of("data", "remote.key"))) // the first start makes the file

  /** The page at `url` as HTML, with its status. */
  def first(url: String): (Int, String) =
    val environment = UiServer.environment()
    val page        = new Office(url, tasks, environment)
    val html        = UiServer.renderToStringAsync(environment)(page)(using environment.executionContext)
    val document    = "<!doctype html>" + Await.result(html, 10.seconds)
    (page.status, document)

  /** Before the server stops: each page gives its browser what the next one needs. */
  def stop(@Observes @Priority(-1) event: Shutdown): Unit = ui.close()

object OpenPages:
  /** Pages that live on this server. What is typed and not saved is kept by the browser, closed with `states`. */
  def of(tasks: Tasks, states: RemoteStates): RemoteUi =
    new RemoteUi(
      visit => new Office(visit.url, tasks, visit.environment),
      RemoteSettings.default.withStates(new RemoteForms(states, forms))
    )

  /** Writes what is in a form and not saved yet: everything of an entity, its id and its version too. */
  private val forms: JsonMapper = OrmJson.configureClient(JsonMapper.builder.access(AccessControl.permitAll)).build()
// #pages

// #deployment
/** Where a browser is connected to its page. */
@ServerEndpoint("/ui")
class UiEndpoint(pages: OpenPages) extends RemoteEndpoint(pages.ui)

/** Every address without a servlet of its own: the program that shows the pages, or a page. */
@WebServlet(urlPatterns = Array("/"))
class Documents(pages: OpenPages) extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    if request.servletPath == s"/${RemoteClient.fileName}" then
      response.contentType = "text/javascript; charset=utf-8"
      response.setHeader("Cache-Control", "public, max-age=31536000, immutable") // its name changes with the program
      response.writer.write(RemoteClient.source)
    else
      val (status, document) = pages.first(request.requestURI + request.queryString.fold("")("?" + _))
      response.status = status
      response.contentType = "text/html; charset=utf-8"
      response.setHeader("Cache-Control", "no-store")
      response.setHeader("Content-Security-Policy", Documents.Policy)
      response.writer.write(document)

object Documents:
  /** Programs and styles come from files of this server alone. Tables and charts place their parts by `style` attributes. */
  private val Policy =
    "default-src 'none'; script-src 'self'; style-src 'self'; style-src-attr 'unsafe-inline'; connect-src 'self'; img-src 'self'; base-uri 'none'"

/** The files in `public/files/`, by the server itself. */
@WebServlet(urlPatterns = Array("/files/*"))
class Files extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    request.servletContext.getNamedDispatcher("default").get.forward(request, response)

/** Adds the endpoint to the server, which CDI starts. */
@Singleton
class Deployment:
  @Produces
  def connections: DeploymentCustomizer = info =>
    info.setResourceManager(ResourceManager.directory("public"))
    val _ = WebSocketDeploymentInfo().addEndpoint(Reflection.of[UiEndpoint]).install(info)
// #deployment

/** Where the server listens: on this computer only, at port 8080. `HOST` and `PORT` change that. */
@Singleton
class Address:
  @Produces
  def startup: ServerStartup =
    ServerStartup(host = sys.env.getOrElse("HOST", "127.0.0.1"), port = sys.env.get("PORT").fold(8080)(_.toInt))

object Server:
  def main(args: Array[String]): Unit =
    val container = SeContainerInitializer().initialize()
    val address   = container.beanManager.getExtension[ServletCdiExtension].running.get.listeners.head.address
    Runtime.getRuntime.addShutdownHook(new Thread(() => container.close()))
    println(s"Tasks on http://localhost:${address.port}/")
