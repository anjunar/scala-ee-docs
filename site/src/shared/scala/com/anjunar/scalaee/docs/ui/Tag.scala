package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer
import com.anjunar.scalaee.ui.html.ElementComponent

/** An HTML element by its name, for the elements of a document Scala EE UI has no class of its own for: `pre`, `code`,
  * `table`, `em`, `blockquote` and the like.
  */
final class Tag(val tagName: String) extends ElementComponent

object Tag {
  def tag(name: String)(body: Tag ?=> Unit)(using AbstractComponent): Tag =
    DslLayer.child(new Tag(name))(body)
}
