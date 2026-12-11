package guides.rest

import scala.concurrent.Await
import scala.concurrent.duration.*

// #serve-imports
import com.anjunar.scalaee.rs.servlet.SeBootstrap
// #serve-imports

object Main:
  // #serve
  def start(port: Int): SeBootstrap.Instance =
    val application = Application.builder(Application.mapper).build() // every problem of the deployment at once
    Await.result(SeBootstrap.start(application, SeBootstrap.Configuration(port = port)), 10.seconds)
  // #serve

  def main(args: Array[String]): Unit =
    val running = start(8080)
    println(s"serving ${running.baseUri}")
