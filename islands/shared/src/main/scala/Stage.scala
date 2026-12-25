package com.anjunar.scalaee.docs.examples

import com.anjunar.scalaee.ui.browser.IslandElement
import com.anjunar.scalaee.ui.component.{AbstractComponent, AbstractCustomComponent}
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.viewport.Viewport.viewport

/** What a live example's element holds: the example, with a place of its own for its windows and messages. */
final class Stage private (example: AbstractComponent) extends AbstractCustomComponent {
  override def compose(): Unit = {
    val _ = viewport { child(example) {} }(using this)
  }
}

object Stage {

  /** Shows the example that `make` has for the element's `name`. `make` can ask for the other attributes, too. */
  def fill(island: IslandElement)(make: (String, String => String) => Option[AbstractComponent]): Unit = {
    val said = (attribute: String) => Option(island.element.getAttribute(attribute)).getOrElse("")
    val name = said("name")
    val _    = island.show(new Stage(make(name, said).getOrElse(new Missing(name))))
  }

  private final class Missing(name: String) extends ElementComponent {
    val tagName = "p"

    override def compose(): Unit = render(this) {
      classes = "doc-missing"
      text(s"No component named '$name'.") {}
    }
  }
}
