package guides.servlet

import scala.concurrent.Await
import scala.concurrent.duration.*

// #server-imports
import com.anjunar.scalaee.http.*
import com.anjunar.scalaee.http.handlers.PathHandler
import com.anjunar.scalaee.servlet.container.Servlets
// #server-imports
import com.anjunar.scalaee.servlet.json.JsonProblems
import com.anjunar.scalaee.http.handlers.AccessLogHandler
import com.anjunar.scalaee.servlet.Authentication

object Main:
  // #deployment
  def deployment(tokens: Map[String, String]) = Servlets.deployment
    .setContextPath("/app")
    .discover("guides.servlet") // @WebServlet, @WebFilter and @WebListener in this package
    .addServlet(Servlets.servlet("me", new Me).addMapping("/me"))
    .addServlet(Servlets.servlet("later", new Later).addMapping("/later").setAsyncSupported(true))
    .addServlet(Servlets.servlet("echo", new Echo).addMapping("/echo"))
    .addFilter(Servlets.filter("bearer", new Bearer(tokens)))
    .addFilterUrlMapping("bearer", "/me")
    .addFilter(Servlets.filter("problems", new JsonProblems))
    .addFilterUrlMapping("problems", "/echo")
  // #deployment

  // #server
  def builder(port: Int): HttpServer.Builder =
    val manager = Servlets.newContainer().addDeployment(deployment(Map("t0k3n" -> "ann")))
    manager.deploy() // a DeploymentException names every problem at once
    val root = PathHandler()
      .addExactPath("/health", exchange => exchange.responseSender.send("ok")) // a handler of the core
      .addPrefixPath("/app", manager.start())                                   // the deployment as a handler
    HttpServer.builder
      .addHttpListener(port, "127.0.0.1")
      .setOption(ServerOptions.RequestTimeout, 60000)
      .setHandler(root)

  def server(port: Int): HttpServer = builder(port).build()
  // #server

  // #access-log
  /** A line per request, in Apache's combined format, to the application's own logging. */
  def logged(builder: HttpServer.Builder, log: String => Unit): HttpServer.Builder =
    builder.wrapHandler(next =>
      new AccessLogHandler(next, line => log(line), user = _.getAttachment(Authentication.Key).map(_.principal.name))
    )
  // #access-log

  // #main
  def main(args: Array[String]): Unit =
    val running   = server(8080)
    val listeners = Await.result(running.start(), 10.seconds) // binding is asynchronous on Node.js
    println(s"listening on ${listeners.map(_.address).mkString(", ")}")
  // #main
