package com.anjunar.blog.frontend

import com.anjunar.scalaee.ui.html.{DocumentHead, HeadEntry}
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Body.body
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.Head.head
import com.anjunar.scalaee.ui.html.Html
import scala.concurrent.ExecutionContext

final class BlogDocument(url: String, api: BlogApi, publicOrigin: String)(using ExecutionContext) extends Html {
  private val documentHead = new DocumentHead
  private val initial = InitialPageData.capture(url)
  private val page = new BlogPage(api, initial, new BlogActions(() => ()), Some(url), publicOrigin)

  def responseStatus: Int = page.responseStatus

  override def compose(): Unit = {
    DocumentHead.provide(documentHead)(using this)
    documentHead.bind(
      HeadEntry.charset(),
      HeadEntry.meta("viewport", "width=device-width, initial-scale=1"),
      HeadEntry.title("Anjunar Journal"),
      HeadEntry.meta("application-origin", publicOrigin),
      HeadEntry.link("icon", "data:,"),
      HeadEntry("style:main", "link", Seq("rel" -> "stylesheet", "href" -> "/style.css")),
      HeadEntry("style:editor", "link", Seq("rel" -> "stylesheet", "href" -> "/editor.css")),
      HeadEntry.script("client", "/main.js", "type" -> "module")
    )(using this)
    val stateHead = documentHead.handle(this)
    own(initial.encoded.observe(value =>
      stateHead.set(
        HeadEntry(
          "application-state",
          "script",
          Seq("id" -> "application-state", "type" -> "application/json", "data-state" -> value)
        )
      )
    ))
    render(this) {
      lang = if (url.takeWhile(_ != '?').split("/").lift(1).contains("de")) "de" else "en"
      head {}
      body {
        div {
          id = "app"
          child(page) {}
        }
      }
    }
  }
}
