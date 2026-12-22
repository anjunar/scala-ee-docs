package next

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.html.ElementComponent
import ember.editor.control.Editor.*
import ember.editor.control.plugins.*

@reflect final class Post:
  val title = Property("")
  val body  = Property("Write **here**.")

final class PostForm(post: Post) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      // #editor
      form(post) {
        input(_.title) {}
        editor(_.body) { basePlugin() }       // post.body, as input(_.title) is post.title
      }
      // #editor
    }
