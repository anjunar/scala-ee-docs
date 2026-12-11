package com.anjunar.blog.server

import scala.concurrent.Await
import scala.concurrent.duration.Duration

import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.orm.Database
import com.anjunar.scalaee.servlet.cdi.ServletCdiExtension

/** The server on the JVM and in its native image: CDI starts Servlet's engine (a virtual thread per request) with the
  * REST API; the ORM's schema is brought up to date before the first request is answered.
  */
object ServerMain:
  // #main-jvm
  def main(args: Array[String]): Unit =
    try
      val container = SeContainerInitializer().initialize()
      val database  = container.select[Database].get
      database.ping()
      Bootstrap.run(container)
      val running = container.beanManager.getExtension[ServletCdiExtension].running
        .getOrElse(throw new IllegalStateException("Servlet's CDI module started no server"))
      val listeners = Await.result(running.listening, Duration(60, "s"))
      listeners.foreach(l => println(s"Scala EE Blog on ${l.protocol}://${l.address.host}:${l.address.port}/"))
    catch
      case error: Throwable =>
        System.err.println(s"The server did not start: $error")
        error.printStackTrace()
        System.exit(1)
  // #main-jvm
