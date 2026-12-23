package com.example.tasks

import com.anjunar.scalaee.remote.PageRequest
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Header.header
import com.anjunar.scalaee.ui.html.Main.main
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

// #office
/** What every page has around it. Each browser window has one of its own, for as long as it is open. */
final class Office(page: PageRequest, tasks: Tasks) extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    val router = new Router(Pages.routes(new TaskPages(tasks)), page.address, Pages.config)(using environment.executionContext)
    Router.provide(router)(using this)
    render(this) {
      header {
        routerLink(Pages(_.tasks)) { text("Tasks") {} }
        routerLink(Pages(_.table)) { text("All of them") {} }
      }
      main { child(router) {} }
    }
// #office
