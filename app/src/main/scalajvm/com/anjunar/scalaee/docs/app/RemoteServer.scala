package com.anjunar.scalaee.docs.app

import com.anjunar.scalaee.docs.ui.DocsFiles
import com.anjunar.scalaee.http.HttpServer
import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.servlet.container.Servlets
import com.anjunar.scalaee.servlet.http.{HttpServlet, HttpServletRequest, HttpServletResponse}
import com.anjunar.scalaee.ui.remote.{RemoteClient, RemoteEndpoint, RemoteUi, Waking}
import com.anjunar.scalaee.ui.ssr.UiServer
import com.anjunar.scalaee.websocket.ServerEndpoint
import com.anjunar.scalaee.websocket.container.WebSocketDeploymentInfo

import java.nio.file.{Files, Path}
import scala.concurrent.Await
import scala.concurrent.duration.DurationInt

/** The same site on a server of the JVM: a page lives there with Scala EE Remote once its reader wants something of it,
  * and until then is the document that was sent. It shows that the library needs no program of the site's own in the
  * browser; the browser check tries it as it tries the site on Node.js.
  *
  * {{{ sbt assets "appJVM/run 8141" }}}
  */
object RemoteServer {

  /** Where the pages are connected. */
  final val Socket = "/ui-socket"

  /** What a page may load: files of this server, and no style or script that is written into it. */
  private val Policy =
    "default-src 'none'; script-src 'self'; style-src 'self'; style-src-attr 'unsafe-inline'; font-src 'self'; connect-src 'self'; img-src 'self' data: blob:; base-uri 'none'"

  /** A page that waits until somebody touches it, or one that comes alive at once: `?live` in its address. */
  def document(url: String): SiteDocument = {
    val waking = if (url.contains("?live")) Waking.AtOnce else Waking.OnTouch
    new SiteDocument(url, "", RemoteClient.script(s"/${RemoteClient.fileName}", Socket, waking))
  }

  val pages: RemoteUi = new RemoteUi(visit => document(visit.url))

  def main(args: Array[String]): Unit = {
    val port = args.headOption.fold(8141)(_.toInt)
    val web  = Path.of("target", "site") // the application's own files; the library's are in its JAR
    val info = Servlets.deployment
    info.addServlet(Servlets.servlet("site", new Site(web)).addMapping("/"))
    val _       = WebSocketDeploymentInfo().addEndpoint(Reflection.of[PageEndpoint]).install(info)
    val manager = Servlets.newContainer().addDeployment(info)
    manager.deploy()
    val server = HttpServer.builder.addHttpListener(port, "127.0.0.1").setHandler(manager.start()).build()
    val bound  = Await.result(server.start(), 10.seconds)
    println(s"Scala EE Docs on the JVM: http://localhost:${bound.head.address.port}/")
    Thread.currentThread.join()
  }

  /** The files, by their names, and every other address a page. */
  private final class Site(web: Path) extends HttpServlet {
    private val types = Map("js" -> "text/javascript", "css" -> "text/css", "svg" -> "image/svg+xml", "woff2" -> "font/woff2")

    override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit = {
      val path = request.requestURI
      types.get(path.drop(path.lastIndexOf('.') + 1)) match {
        case Some(kind) =>
          file(path) match {
            case Some(bytes) =>
              response.contentType = s"$kind; charset=utf-8"
              response.setHeader("Cache-Control", "no-cache")
              response.outputStream.write(bytes)
            case None => response.sendError(HttpServletResponse.SC_NOT_FOUND)
          }
        case None =>
          val shown = document(path + request.queryString.fold("")("?" + _))
          val made  = UiServer.environment()
          val html  = Await.result(UiServer.renderToStringAsync(made)(shown)(using made.executionContext), 10.seconds)
          response.status = shown.status
          response.contentType = "text/html; charset=utf-8"
          response.setHeader("Cache-Control", "no-store")
          response.setHeader("Content-Security-Policy", Policy)
          response.writer.write("<!doctype html>" + html)
      }
    }

    private def file(path: String): Option[Array[Byte]] = path match {
      case s"/assets/$name" if DocsFiles.all.contains(name) =>
        Option(classOf[SiteDocument].getResourceAsStream(s"/${DocsFiles.Directory}/$name")).map(_.readAllBytes)
      case _ if path == s"/${RemoteClient.fileName}" => Some(RemoteClient.source.getBytes("UTF-8"))
      case _ =>
        val asked = web.resolve(path.drop(1)).normalize
        Option.when(asked.startsWith(web) && Files.isRegularFile(asked))(Files.readAllBytes(asked))
    }
  }
}

@ServerEndpoint(RemoteServer.Socket)
class PageEndpoint extends RemoteEndpoint(RemoteServer.pages)
