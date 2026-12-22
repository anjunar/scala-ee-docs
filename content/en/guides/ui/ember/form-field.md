# The editor in a form

In a form the editor is a field like an input: it finds its property in the model by its name, obeys the same constraints, and
is sent with the rest.

<details><summary>Imports</summary>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Controls.scala#imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Editable.{editable, editable_=}
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.forms.InputContainer.inputContainer
import com.anjunar.scalaee.ui.forms.Placeholder.{placeholder, placeholder_=}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaPressed, ariaPressed_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.validation.constraints.{NotBlank, Size}
import ember.editor.control.{MediaUploader, UploadedMediaReference}
import ember.editor.control.Editor.*
import ember.editor.control.plugins.*
import org.scalajs.dom

import scala.concurrent.{Future, Promise}
import scala.scalajs.js
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/form-field "component: ember/form-field")

```scala src=guides/ember/src/main/scala/guides/ember/demo/Controls.scala#field-model
@reflect final class Post:
  @NotBlank val title                            = Property("")
  @NotBlank @Size(min = 0, max = 120) val body   = Property("Write **here**.") // Markdown
```

```scala src=guides/ember/src/main/scala/guides/ember/demo/Controls.scala#field
final class FormFieldExample extends ElementComponent:
  val tagName = "div"

  private val post = Post()
  private val sent = Property("Nothing sent yet.")

  override def compose(): Unit =
    render(this) {
      form(post) { mounted ?=>
        classes = "demo-form demo-form--wide"
        inputContainer("Title") { input(_.title) {} }
        editor("body") {             // bound to post.body by its name
          showModeActions = false
          basePlugin()
          listPlugin()
          linkPlugin()
        }
        div {
          classes = "demo-actions"
          button("Send") { buttonType("submit") }
        }
        on("submit") { _ =>
          sent.set(
            if mounted.validate() then s"Sent: ${post.title.get}\n${post.body.get}"
            else "Please correct the form."
          )
        }
      }
      div { classes = "demo-result"; text(sent) {} }
    }
```

Delete the text and press Send: `@NotBlank` speaks up under the editor, as it would under an input. The constraints are the
ones of [Scala EE Validation](../../validation/index.md), so the server checks the same class again.

`@Size` counts the characters of the Markdown, not those a reader sees. A limit on the words belongs into
[a rule of the editor](extensions.md#a-rule).

## Name the member by a selector

> [!IMPORTANT]
> New in Ember 3.8, which is not released yet.

In a form over a model the editor takes a selector, as `input` does:

```scala src=next/server/src/main/scala/next/PostForm.scala#editor
form(post) {
  input(_.title) {}
  editor(_.body) { basePlugin() }       // post.body, as input(_.title) is post.title
}
```

A member that the model does not have is a compile error, and so is one that holds no text; `editor("body")` finds that out when
the page is shown. The braces have to be there, also when they are empty. The name stays for a form whose fields are not known at
compile time, and for an editor without a form.

With Scala EE UI 1.2 a server [on the JVM](../rendering.md#on-the-jvm) renders the editor as well.

## Without JavaScript

The server renders a `textarea` with the name of the property and the Markdown in it. It can be filled in and sent before any
script has run, or without one. Once the editor is live the text area is hidden, but it stays in the form and keeps the
current value, so a plain `submit` sends it.

```scala src=guides/ember/src/test/scala/guides/ember/EmberSuite.scala#form-use
val article = Article()
article.body.set("## Notes\n\nFirst *draft*.\n")
val root = new SsrRoot()  // rendered as the server renders it
Runtime.mountRoot(new ArticleForm(article), root, UiServer.environment())
val html = root.collectHtml()
// works without JavaScript too
assert(html.contains("<textarea") && html.contains("First *draft*."), html)
```

What somebody typed before the script was there is not lost either: the editor reads the text area's value, not the one the
server had sent.

## A page with more than one editor

Each has its own name, its own undo and its own toolbar. The name is also the prefix of the parameter that switches between
reading and writing, `?body.editor=editable`, so two editors on one page switch independently.

## Reading the value

| | |
|---|---|
| `model.body.get` | the Markdown, after every change |
| `valueProperty` | the same inside the editor's block, for an editor without a form |
| `messages` | what the constraints say at the moment |
| `mediaStatusProperty` | how many images are still on their way, and the last error |

Wait for `mediaStatusProperty.pending` to be zero before you send: an image that is still being uploaded is not in the text
yet.

<!-- pages: written by docsSync -->

---

[← The editor control](control.md) · [Contents](../../../SUMMARY.md) · [The document →](document.md)
