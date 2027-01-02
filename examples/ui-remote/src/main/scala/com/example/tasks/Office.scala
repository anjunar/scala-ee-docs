package com.example.tasks

import com.anjunar.scalaee.ui.component.UiEnvironment
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.{lang, lang_=}
import com.anjunar.scalaee.ui.html.Body.body
import com.anjunar.scalaee.ui.html.Head.head
import com.anjunar.scalaee.ui.html.Header.header
import com.anjunar.scalaee.ui.html.Main.main
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.{DocumentHead, HeadEntry, Html}
import com.anjunar.scalaee.ui.remote.RemoteClient
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

// #office
/** The document around every page. The server renders one for the first answer, and each browser window has one of its own
  * that lives, for as long as somebody uses it.
  */
final class Office(url: String, tasks: Tasks, environment: UiEnvironment) extends Html:
  private val router = new Router(Pages.routes(new TaskPages(tasks)), url, Pages.config)(using environment.executionContext)
  private val top    = new DocumentHead

  /** The status of the first answer: 404 for an address without a page. */
  def status: Int = router.responseStatus.get

  override def compose(): Unit =
    DocumentHead.provide(top)(using this)
    Router.provide(router)(using this)
    top.bind(
      HeadEntry.charset(),
      HeadEntry.meta("viewport", "width=device-width, initial-scale=1"),
      HeadEntry.title("Tasks"),
      HeadEntry.styleSheet("/files/tasks.css"),
      HeadEntry.styleSheet("/files/chart.css"),
      RemoteClient.script(s"/${RemoteClient.fileName}", socket = "/ui") // the program that shows the page, and where it connects
    )(using this)
    render(this) {
      lang = "en"
      head {}
      body {
        header {
          routerLink(Pages(_.tasks)) { text("Tasks") {} }
          routerLink(Pages(_.table)) { text("All of them") {} }
          routerLink(Pages(_.progress)) { text("Progress") {} }
        }
        main { child(router) {} }
      }
    }
// #office
