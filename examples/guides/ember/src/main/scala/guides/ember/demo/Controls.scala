package guides.ember.demo

// #imports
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
// #imports

// #control
final class ControlExample extends ElementComponent:
  val tagName = "div"

  private val writable = Property(true)
  private val source   = Property(false)
  private val words    = Property(
    "## A control\n\nIts value is **Markdown**.\n\n- in a form\n- or alone\n"
  )

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button("Writable") {
          ariaPressed = writable
          onClick(_ => writable.set(!writable.get))
        }
        button("Markdown source") {
          ariaPressed = source
          onClick(_ => source.set(!source.get))
        }
      }
      editor("control", standalone = true) {
        placeholder = "Write something …"
        value = words.get
        editable = writable      // the same property: a switch outside, or the editor's own
        markdownMode = source
        showModeActions = false  // the buttons above do it here
        ribbonToolbar()          // or menuToolbar(), floatingToolbar()

        basePlugin()             // paragraphs, marks, undo
        headingPlugin()
        listPlugin()
        linkPlugin()
        imagePlugin()
        tablePlugin()
        codePlugin()
        horizontalRulePlugin()

        own(valueProperty.observe(words.set))
      }
      div { classes = "demo-result"; text(words) {} }
    }
// #control

// #field-model
@reflect final class Post:
  @NotBlank val title                            = Property("")
  @NotBlank @Size(min = 0, max = 120) val body   = Property("Write **here**.") // Markdown
// #field-model

// #field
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
// #field

// #upload
/** In place of a server: a second later the file has an address. */
final class StandInUploader(address: String) extends MediaUploader:
  def upload(file: dom.File, signal: dom.AbortSignal): Future[UploadedMediaReference] =
    val answer = Promise[UploadedMediaReference]()
    js.timers.setTimeout(1000.0) {
      // the editor was closed
      if signal.aborted then answer.failure(js.JavaScriptException("cancelled"))
      else if file.size > 2_000_000 then
        answer.failure(RuntimeException(s"${file.name} is larger than 2 MB"))
      else answer.success(UploadedMediaReference(src = address, mediaId = file.name))
    }
    answer.future

final class UploadExample(address: String) extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      editor("upload", standalone = true) {
        value = "Choose an image with the toolbar, or paste one.\n"
        showModeActions = false
        mediaUploader = StandInUploader(address)
        basePlugin()
        imagePlugin()
      }
    }
// #upload
