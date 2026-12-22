package com.example.tasks

import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}
import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.servlet.cdi.{ServerStartup, ServletCdiExtension}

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
