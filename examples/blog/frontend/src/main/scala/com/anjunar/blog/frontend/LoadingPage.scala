package com.anjunar.blog.frontend

import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.ElementComponent

final class LoadingPage extends ElementComponent {
  val tagName = "p"

  override def compose(): Unit =
    render(this) {
      classes = "loading-state"
      role = "status"
      text(i18n"Loading posts…") {}
    }
}
