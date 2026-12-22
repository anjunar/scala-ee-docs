package com.example.tasks

import com.anjunar.scalaee.orm.Database
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.{lang, lang_=}
import com.anjunar.scalaee.ui.html.{DocumentHead, HeadEntry, Html}
import com.anjunar.scalaee.ui.html.Body.body
import com.anjunar.scalaee.ui.html.Head.head
import com.anjunar.scalaee.ui.html.Header.header
import com.anjunar.scalaee.ui.html.Main.main
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.remote.RemoteClient
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

import scala.concurrent.ExecutionContext

// #document
/** The whole document, `<html>` included, at `url`: once for the server's first answer, then for the browser that shows it. */
final class Document(url: String, database: Database)(using ExecutionContext) extends Html:
  private val router = new Router(Pages.routes(new TaskPages(database)), url, Pages.config)
  private val top    = new DocumentHead

  /** The page's HTTP status. */
  def status: Int = router.responseStatus.get

  override def compose(): Unit =
    DocumentHead.provide(top)(using this)
    Router.provide(router)(using this)
    top.bind(
      HeadEntry.charset(),
      HeadEntry.meta("viewport", "width=device-width, initial-scale=1"),
      HeadEntry.title("Tasks"),
      HeadEntry.link("icon", "data:,"),
      HeadEntry.link("stylesheet", "/style.css"),
      RemoteClient.script(src = s"/${RemoteClient.fileName}", socket = "/ui")
    )(using this)
    render(this) {
      lang = "en"
      head {}
      body {
        header { routerLink(Pages(_.tasks)) { text("Tasks") {} } }
        main { child(router) {} }
      }
    }
// #document
