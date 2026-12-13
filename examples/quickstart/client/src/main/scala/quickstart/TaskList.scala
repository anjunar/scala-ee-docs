// #component
package quickstart

import com.anjunar.scalaee.property.ListProperty
import com.anjunar.scalaee.rs.client.DeferredCalls
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.html.AttributeDsl.{placeholder, placeholder_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.statement.foreach

import scala.concurrent.ExecutionContext

/** The page: a form over a new task, and the list of the tasks the server keeps. */
final class TaskList(tasks: DeferredCalls[TasksApi]) extends ElementComponent:
  val tagName = "main"

  private val shown = ListProperty[Task]()

  override def compose(): Unit =
    given ExecutionContext = environment.executionContext
    tasks(_.list()).foreach(shown.setAll)

    render(this) {
      heading(1) { text("Tasks") {} }

      val draft = new Task
      form(draft) { mounted ?=>
        val title = input(_.title) { placeholder = "What needs doing?" }
        button("Add") { buttonType("submit") }
        paragraph { text(title.messages.map(_.mkString(" "))) {} }

        on("submit") { _ =>
          if mounted.validate() then
            val task = new Task
            task.title.set(draft.title.get)
            tasks(_.add(task)).foreach { saved =>
              shown.add(saved)
              draft.title.set("")
              mounted.resetInteractionState()
            }
        }
      }

      ul {
        foreach(shown) { task => li { text(task.title) {} } }
      }
    }
// #component
