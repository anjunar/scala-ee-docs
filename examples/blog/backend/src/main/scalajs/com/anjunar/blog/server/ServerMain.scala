package com.anjunar.blog.server

import scala.scalajs.js
import scala.scalajs.js.wasm.JSPI.allowOrphanJSAwait

import com.anjunar.scalaee.cdi.context.Contexts
import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.http.spi.{Suspension, SuspensionInterceptor}
import com.anjunar.scalaee.orm.Database
import com.anjunar.scalaee.servlet.cdi.ServletCdiExtension

/** The server on Node.js: CDI starts Servlet's engine with the REST API; the ORM's schema is brought up to date before
  * the first request is answered. The whole program is one `js.async` turn, so that the start may wait for PostgreSQL
  * in direct style as every request does.
  */
object ServerMain:

  /** Every wait of a request runs with its CDI contexts unbound, so that another request's turn never sees them. */
  private val suspensions = new SuspensionInterceptor:
    def around[T](suspend: () => T): T = Contexts.unbound(suspend())

  // #main-node
  def main(args: Array[String]): Unit =
    val done = js.async {
      Suspension.addInterceptor(suspensions)
      // Every wait for PostgreSQL is one of Servlet's suspensions, also those before the REST provider opens a unit.
      com.anjunar.scalaee.orm.spi.Waits.add(com.anjunar.scalaee.orm.rs.OrmRest.suspension)
      val container = SeContainerInitializer().initialize()
      val database  = container.select[Database].get
      database.ping()
      Bootstrap.run(container)
      val running = container.beanManager.getExtension[ServletCdiExtension].running
        .getOrElse(throw new IllegalStateException("Servlet's CDI module started no server"))
      import scala.scalajs.js.JSConverters.*
      import scala.concurrent.ExecutionContext.Implicits.global
      val listeners = js.await(running.listening.toJSPromise)
      listeners.foreach(l => println(s"Scala EE Blog on ${l.protocol}://${l.address.host}:${l.address.port}/"))
    }
  // #main-node
    val failed: js.Function1[Any, Unit | js.Thenable[Unit]] = error =>
      System.err.println(s"The server did not start: $error")
      error match
        case t: Throwable => t.printStackTrace()
        case _            => ()
      js.Dynamic.global.process.exit(1)
      ()
    done.`catch`[Unit](failed)

// #direct-style
/** Node.js's own setting: Servlet's engine serves requests in direct style, so that a request waits for PostgreSQL as
  * if it blocked while the event loop serves the others.
  */
@com.anjunar.scalaee.cdi.inject.Singleton
class NodeProducers:
  @com.anjunar.scalaee.cdi.inject.Produces
  def directStyle(): com.anjunar.scalaee.servlet.cdi.HttpServerCustomizer =
    builder => builder.setOption(com.anjunar.scalaee.http.ServerOptions.DirectStyle, true)
// #direct-style
