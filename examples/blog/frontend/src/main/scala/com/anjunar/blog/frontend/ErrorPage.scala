package com.anjunar.blog.frontend

import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.i18n.{I18nRuntime, i18n}
import com.anjunar.scalaee.ui.html.HeadEntry
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.html.ElementComponent

final class ErrorPage(status: Int, actions: BlogActions) extends ElementComponent {
  val tagName = "section"

  override def compose(): Unit = {
    val message = status match {
      case 401 => i18n"Sign in required"
      case 403 => i18n"Access denied"
      case 404 => i18n"Post not found"
      case 400 => i18n"Invalid page"
      case _   => i18n"Posts are unavailable"
    }
    PageHead.current(using this).foreach(_.bind(
      HeadEntry.title(I18nRuntime.require(using this).resolveNow(message) + " — Anjunar Journal"),
      HeadEntry.meta("robots", "noindex, follow")
    )(using this))
    render(this) {
      classes = "error-state"
      role = "alert"
      heading(1) {
        text(status match {
          case 401 => i18n"Sign in required"
          case 403 => i18n"Access denied"
          case 404 => i18n"Post not found"
          case 400 => i18n"Invalid page"
          case _   => i18n"Posts are unavailable"
        }) {}
      }
      paragraph {
        text(status match {
          case 401 => i18n"Sign in to open the editorial workspace."
          case 403 => i18n"Your account does not have access to this workspace."
          case 404 => i18n"This post is not available to read."
          case 400 => i18n"Open the latest posts to start again."
          case _   => i18n"We could not load the posts. Please try again."
        }) {}
      }
      if (status == 503) {
        button(i18n"Try again") {
          buttonType("button")
          onClick(_ => actions.retry())
        }
      }
      if (status == 401 || status == 403) {
        paragraph { routerLink("/account") { text(i18n"Your account") {} } }
      }
      routerLink("/") { text(i18n"Back to latest posts") {} }
    }
  }
}
