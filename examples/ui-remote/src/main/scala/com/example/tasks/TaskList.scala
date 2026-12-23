package com.example.tasks

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.remote.Remote
import com.anjunar.scalaee.ui.browser.EventRule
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
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.statement.foreach

/** The start page: a form for a new task, and all tasks as the database has them, each with its box to tick. */
final class TaskList(tasks: Tasks, found: Seq[Task]) extends ElementComponent:
  val tagName = "section"

  private val shown = Property(found)

  override def compose(): Unit =
    // #live
    // Whoever changes a task, in this window or another one: this page reads them again, on its own thread.
    own(tasks.onChange(() => Remote.later(shown.set(tasks.all))(using this)))
    // #live

    render(this) {
      heading(1) { text("What needs doing?") {} }

      // #add
      form(new Task) { fresh ?=>
        val title = input(_.title) { placeholder = "A new task"; ariaLabel = "Title" }
        button("Add") { buttonType("submit") }
        Messages.of(title)

        on("submit", EventRule.prevent) { _ =>
          if fresh.validate() then
            Remote.later:
              tasks.add(fresh.value.get)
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

            // #tick
            on("change") { _ => Remote.later(tasks.tick(task.get.id.get, done.value.get)) }
            // #tick
          }
        }
      }
    }
