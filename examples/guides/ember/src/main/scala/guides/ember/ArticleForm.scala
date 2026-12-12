package guides.ember

import com.anjunar.scalaee.reflection.annotation.reflect

// #form-imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.html.ElementComponent
import ember.editor.control.Editor.*
import ember.editor.control.plugins.{basePlugin, headingPlugin, linkPlugin, listPlugin}
// #form-imports

// #form
@reflect final class Article:
  val title = Property("")
  val body  = Property("") // Markdown

final class ArticleForm(article: Article) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      form(article) {
        input(_.title) {}
        // a field of the form like any other, bound to article.body by its name
        editor("body") {
          // paragraphs, marks, undo; the plug-ins decide what the toolbar offers
          basePlugin()
          headingPlugin()
          listPlugin()
          linkPlugin()
        }
      }
    }
// #form
