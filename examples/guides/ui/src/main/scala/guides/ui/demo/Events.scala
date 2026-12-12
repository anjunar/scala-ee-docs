package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{ListProperty, Property, computed}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaPressed, ariaPressed_=, tabIndex, tabIndex_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick, onDoubleClick}
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import org.scalajs.dom
// #imports

import com.anjunar.scalaee.ui.component.UiThread
import scala.concurrent.{ExecutionContext, Future, Promise}
import scala.concurrent.duration.DurationInt
import scala.util.{Failure, Success}

// #button
final class ButtonDemo extends ElementComponent:
  val tagName = "div"

  private val clicks = Property(0)
  private val bold   = Property(false)

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button("Click me") {
          buttonType("button")         // without it, a button inside a form submits the form
          onClick(_ => clicks.modify(_ + 1))
        }
        button(clicks.map(n => s"Clicked $n times")) {   // a label that follows a holder
          disabled = clicks.map(_ == 0)
          onClick(_ => clicks.set(0))
        }
        button("Bold") {
          buttonType("button")
          ariaPressed = bold                      // a toggle says so to assistive technology
          onClick(_ => bold.modify(!_))
        }
      }
      paragraph {
        classes = "demo-result"
        classIf("demo-bold", bold)
        text("The text the toggle changes.") {}
      }
    }
// #button

// #events
final class PointerDemo extends ElementComponent:
  val tagName = "div"

  private val last = Property("Move, double-click, or press a key in the box.")

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-pad"
        tabIndex = 0                                   // focusable, so that it receives keys
        on("pointermove") { event =>
          val pointer = event.raw.asInstanceOf[dom.PointerEvent]
          last.set(s"pointer at ${pointer.clientX.toInt}, ${pointer.clientY.toInt}")
        }
        onDoubleClick(_ => last.set("double click"))
        on("keydown") { event =>
          val key = event.raw.asInstanceOf[dom.KeyboardEvent].key
          if key != "Tab" then                           // Tab keeps moving the focus
            event.preventDefault()
            last.set(s"key $key")
        }
        text(last) {}
      }
    }
// #events

// #async
final class SaveDemo extends ElementComponent:
  val tagName = "div"

  private val saving = Property(false)
  private val result = Property("Not saved yet.")

  override def compose(): Unit =
    given ExecutionContext = environment.executionContext // the UI thread, in a batch
    render(this) {
      div {
        classes = "demo-actions"
        button(saving.map(if _ then "Saving…" else "Save")) {
          disabled = saving                   // no second click while the first is under way
          onClick { _ =>
            saving.set(true)
            save().onComplete { outcome =>
              saving.set(false)
              result.set(outcome match
                case Success(number) => s"Saved as number $number."
                case Failure(error)  => s"Not saved: ${error.getMessage}"
              )
            }
          }
        }
      }
      paragraph { classes = "demo-result"; text(result) {} }
    }
// #async

  private var calls = 0

  /** Stands for a call to the server: every third one fails. */
  private def save(): Future[Int] =
    val answer = Promise[Int]()
    calls += 1
    val number = calls
    UiThread.schedule(900.millis) {
      if number % 3 == 0 then answer.failure(new RuntimeException("the server is busy")) else answer.success(number)
    }(using this)
    answer.future
