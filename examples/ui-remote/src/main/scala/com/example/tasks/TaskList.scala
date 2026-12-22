package com.example.tasks

import com.anjunar.scalaee.orm.{Database, Session}
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.CheckboxInput.checkboxInput
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, placeholder, placeholder_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.remote.RemoteUi.later
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.statement.foreach

/** The start page: a form for a new task, and all tasks as the database has them, each with its box to tick. */
final class TaskList(database: Database, tasks: Seq[Task]) extends ElementComponent:
  val tagName = "section"

  private val shown = Property(tasks)

  override def compose(): Unit =
    // #live
    // Runs again after every commit that changed a task, wherever in the application that was.
    if Rendering.isLive(using this) then
      val query = database.live:
        val now = TaskPages.all
        later(shown.set(now))(using this)
      own(Subscription.onClose(query.close()))
    // #live

    render(this) {
      heading(1) { text("What needs doing?") {} }

      // #add
      form(new Task) { fresh ?=>
        val title = input(_.title) { placeholder = "A new task"; ariaLabel = "Title" }
        button("Add") { buttonType("submit") }
        Messages.of(title)

        on("submit") { _ =>
          if fresh.validate() then
            later:
              database.session(Session.current.save(fresh.value.get))
              fresh.setModel(new Task)
              fresh.resetInteractionState()
        }
      }
      // #add

      ul {
        foreach(shown, _.id.get) { task =>
          li {
            val done = checkboxInput("done", standalone = true) { ariaLabel = "Done" }
            done.own(task.observe(now => done.value.set(now.done.get)))
            routerLink(Pages(_.task(task.get.id.get))) { text(task.map(_.title.get)) {} }

            on("change") { _ =>
              later:
                database.session:
                  Session.current.find[Task](task.get.id.get).foreach { found =>
                    found.done.set(done.value.get)
                    Session.current.save(found)
                  }
            }
          }
        }
      }
    }
