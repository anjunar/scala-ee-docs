package guides.ember.demo

// #imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.{input, stringValueProperty}
import com.anjunar.scalaee.ui.forms.InputContainer.inputContainer
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.statement.dynamic
import ember.editor.core.EditorError
import ember.editor.toolbar.{DialogTarget, EditorDialogService}
// #imports

// #ask
/** What a toolbar button asks for, in two fields below the toolbar. `capture` remembers the place,
  * so the words stay chosen while the focus is here, whatever else changes the text meanwhile.
  */
final class AskForm(service: EditorDialogService, backToText: () => Unit)
    extends ElementComponent:
  val tagName = "div"

  private final case class Question(
      first: String,
      second: String,
      place: DialogTarget,
      answer: (DialogTarget, String, String) => Either[EditorError, Unit]
  )

  private val question = Property(Option.empty[Question])
  private val one      = Property("")
  private val other    = Property("")
  private val problem  = Property("")

  def ask(first: (String, String), second: (String, String))(
      answer: (DialogTarget, String, String) => Either[EditorError, Unit]
  ): Either[EditorError, Unit] =
    service.capture().map { place =>
      one.set(first._2)
      other.set(second._2)
      problem.set("")
      question.set(Some(Question(first._1, second._1, place, answer)))
    }

  override def compose(): Unit =
    render(this) {
      dynamic(question)(_.foreach { asked =>  // built anew for every question
        form { (_: Form[Any]) ?=>
          classes = "demo-form"
          inputContainer(asked.first) {
            input("first") { own(stringValueProperty.bindBidirectional(one)) }
          }
          inputContainer(asked.second) {
            input("second") { own(stringValueProperty.bindBidirectional(other)) }
          }
          paragraph { classes = "demo-error"; text(problem) {} }
          button("Apply") { buttonType("submit") }
          button("Cancel") { onClick(_ => close(asked)) }
          on("submit") { _ =>
            asked.answer(asked.place, one.get, other.get) match
              case Right(_) =>
                question.set(None)            // the place is used up
                backToText()
              // the fields stay as they are
              case Left(error) => problem.set(error.message)
          }
        }
      })
    }

  private def close(asked: Question): Unit =
    service.cancel(asked.place)
    question.set(None)
    backToText()
// #ask
