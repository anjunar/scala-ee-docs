package guides.services

// #imports
import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.rs.client.DeferredCalls
import com.anjunar.scalaee.ui.cdi.inject
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.forms.InputContainer.inputContainer
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.FetchComponent.fetch
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.rest.{Calls, ServerViolations}
import com.anjunar.scalaee.ui.statement.{foreach, when}

import scala.concurrent.ExecutionContext
import scala.util.{Failure, Success}
// #imports

// #page
final class TasksPage extends ElementComponent:
  val tagName = "main"

  private val shown = ListProperty[Task]()

  override def compose(): Unit =
    given ExecutionContext = environment.executionContext
    render(this) {
      val tasks = inject[DeferredCalls[TasksApi]]         // the client: a bean

      heading(1) { text("Tasks") {} }
      fetch(() => Calls.call(tasks)(_.list())(shown.setAll)) { _ =>
        ul { foreach(shown)(task => child(new TaskRow(tasks, task)) {}) }
        child(new NewTask(tasks, shown.add)) {}
      } { error =>
        paragraph { classes = "error"; text(s"No tasks: ${error.getMessage}") {} }
      }
    }
// #page

// #row
final class TaskRow(tasks: DeferredCalls[TasksApi], task: Task) extends ElementComponent:
  val tagName = "li"

  private val problem = Property("")

  override def compose(): Unit =
    render(this) {
      text(task.title) {}
      button(task.done.map(if _ then "Open again" else "Done")) { onClick(_ => toggle()) }
      when(problem.map(_.nonEmpty)) { paragraph { classes = "error"; text(problem) {} } }
    }

  private def toggle(): Unit =
    task.done.set(!task.done.get)                       // shown at once
    Calls.callTry(tasks)(_.save(task.id.get, task)) {
      case Success(_)     => problem.set("")
      case Failure(error) =>
        task.done.set(!task.done.get)                   // and taken back
        problem.set(s"Not saved: ${error.getMessage}")
    }(using this)
// #row

// #form
final class NewTask(tasks: DeferredCalls[TasksApi], added: Task => Unit)
    extends ElementComponent:
  val tagName = "div"

  private val sending = Property(false)
  private val problem = Property("")

  override def compose(): Unit =
    render(this) {
      form(new Task) { mounted ?=>
        inputContainer("New task") { input(_.title) {} }
        button("Add") { buttonType("submit"); disabled = sending }
        paragraph { classes = "error"; text(problem) {} }

        on("submit") { _ =>
          if mounted.validate() && !sending.get then
            sending.set(true)
            problem.set("")
            Calls.callTry(tasks)(_.add(mounted.valueProperty.get)) { answer =>
              sending.set(false)
              answer match
                case Success(saved) =>
                  added(saved)
                  mounted.setModel(new Task)            // an empty form again
                  mounted.resetInteractionState()
                case Failure(error) =>
                  ServerViolations.of(error) match
                    case Some(found) => mounted.setServerViolations(found)
                    case None        => problem.set(s"Not saved: ${error.getMessage}")
            }
        }
      }
    }
// #form
