package com.example.tasks

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Control
import com.anjunar.scalaee.ui.html.AttributeDsl.{role, role_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

/** What a page says when something is not right. */
object Messages:

  /** Beside a field: the constraints of the model that what is typed breaks. */
  def of(field: Control[?])(using AbstractComponent): Unit =
    val _ = span {
      classes = "problem"
      text(field.messages.map(_.mkString(" "))) {}
    }

  /** Below a form: why it was not saved. */
  def of(problem: Property[String])(using AbstractComponent): Unit =
    val _ = paragraph {
      classes = "problem"
      role = "alert"
      text(problem) {}
    }

/** The page for an address that has none. */
final class NotFound extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      heading(1) { text("Page not found") {} }
      paragraph { routerLink(Pages(_.tasks)) { text("All tasks") {} } }
    }
