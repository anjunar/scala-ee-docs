package com.anjunar.blog.frontend

import org.scalajs.dom
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.{AttributeDsl, PropertyDsl}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.property.ReadOnlyProperty
import com.anjunar.scalaee.ui.html.ElementComponent

// A native file input has browser-owned File objects, not a string form value.
final class ImageFileInput(blocked: ReadOnlyProperty[Boolean], selected: dom.File => Unit)
    extends ElementComponent {
  val tagName = "input"

  override def compose(): Unit =
    render(this) {
      AttributeDsl.setAttribute("id", "post-cover-file")
      AttributeDsl.setAttribute("type", "file")
      AttributeDsl.setAttribute("accept", "image/jpeg,image/png")
      AttributeDsl.setAttribute("aria-describedby", "post-cover-help post-cover-errors")
      own(blocked.observe(value => PropertyDsl.setProperty("disabled", value)))
      on("change") { event =>
        if (!blocked.get) event.raw match {
          case raw: dom.Event => raw.target match {
              case input: dom.HTMLInputElement =>
                Option(input.files).filter(_.length > 0).foreach(files => selected(files(0)))
              case _ => ()
            }
          case _ => ()
        }
        PropertyDsl.setProperty("value", "")
      }
    }
}
