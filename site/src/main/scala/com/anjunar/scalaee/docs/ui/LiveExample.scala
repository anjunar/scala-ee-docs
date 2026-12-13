package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaHidden, ariaHidden_=, setAttribute}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.viewport.Viewport
import com.anjunar.scalaee.ui.viewport.Viewport.viewport

/** An example running in the page: the component whose code the page shows, in an interactive studio frame. Windows,
  * notifications and overlays need a viewport; an application that has none at its root gets one around the example.
  */
final class LiveExample(name: String, make: () => AbstractComponent) extends ElementComponent {
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      classes = "doc-live"
      setAttribute("data-example", name)
      div {
        classes = "doc-live__header"
        span {
          classes = "doc-live__label"
          span { classes = "doc-live__dot"; ariaHidden = true }
          text(DocsMessages.live) {}
        }
        span { classes = "doc-live__hint"; text(DocsMessages.liveInteractive) {} }
      }
      div {
        classes = "doc-live__stage"
        if (Viewport.current.isEmpty) viewport { child(make()) {} }
        else child(make()) {}
      }
    }
}
