package com.example.tasks

import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}
import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.http.ResourceManager
import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.json.mapper.spi.AccessControl
import com.anjunar.scalaee.orm.json.OrmJson
import com.anjunar.scalaee.remote.{Remote, RemoteSettings}
import com.anjunar.scalaee.servlet.annotation.WebServlet
import com.anjunar.scalaee.servlet.cdi.{DeploymentCustomizer, ServerStartup, ServletCdiExtension}
import com.anjunar.scalaee.servlet.http.{HttpServlet, HttpServletRequest, HttpServletResponse}

import java.nio.file.Path

// #deployment
/** Adds the pages to the server, which CDI starts. */
@Singleton
class Deployment(tasks: Tasks):
  @Produces
  def pages: DeploymentCustomizer = info =>
    val settings = RemoteSettings()
      .setTitle("Tasks")
      .addStyles("/files/tasks.css")
      .setAnonymous(true)                                       // this application has no login
      .setSecretFile(Path.of("data", "remote.key"))             // what is typed outlives a restart; the first start makes the file
      .setFormMapper(Deployment.forms)
    val _ = Remote.install(info.setResourceManager(ResourceManager.directory("public")), settings)(page => new Office(page, tasks))

object Deployment:
  /** Writes what is in a form and not saved yet: everything of an entity, its id and its version too. */
  val forms: JsonMapper = OrmJson.configureClient(JsonMapper.builder.access(AccessControl.permitAll)).build()

/** The files in `public/files/`, by the server itself. Every other address is a page. */
@WebServlet(urlPatterns = Array("/files/*"))
class Files extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    request.servletContext.getNamedDispatcher("default").get.forward(request, response)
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
    println(s"Tasks on http://localhost:${address.port}/")
