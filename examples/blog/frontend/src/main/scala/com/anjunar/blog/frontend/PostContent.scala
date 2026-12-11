package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogPost, ContentFormat}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.statement.when
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.property.ReadOnlyProperty
import ember.editor.control.Editor.*
import com.anjunar.scalaee.ui.html.ElementComponent

/** One document renderer shared by the public post and the editorial preview. */
final class PostContent(content: ReadOnlyProperty[String], format: ReadOnlyProperty[ContentFormat]) extends ElementComponent {
  def this(post: BlogPost) = this(post.content, post.contentFormat)
  val tagName = "div"

  override def compose(): Unit = render(this) {
    classes = "post-content"
    when(format.map(_ == ContentFormat.MARKDOWN)) {
      editor("content", standalone = true) { document ?=>
        classes = "post-document"
        editable = false
        showModeActions = false
        mediaUrlPolicy = PostMarkdown.mediaPolicy
        document.own(content.observe(next => value = Option(next).getOrElse("")))
      }
    }
    when(format.map(_ != ContentFormat.MARKDOWN)) {
      div { classes = "post-plain-text"; text(content.map(value => Option(value).getOrElse(""))) {} }
    }
  }
}
