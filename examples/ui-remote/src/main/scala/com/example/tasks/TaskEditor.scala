package com.example.tasks

import com.anjunar.scalaee.orm.StaleAggregate
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.remote.RemoteUi.later
import com.anjunar.scalaee.ui.browser.EventRule
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.CheckboxInput.checkboxInput
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.forms.TextAreaInput.textAreaInput
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.{DocumentHead, ElementComponent, HeadEntry}
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Label.label
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.Router

/** One task: its form, bound to it, so that the heading follows what is typed. */
final class TaskEditor(editing: Editing) extends ElementComponent:
  val tagName = "section"

  private val task    = editing.task
  private val problem = Property("")

  override def compose(): Unit =
    own(Subscription.onClose(editing.close()))
    DocumentHead.requireCurrent(using this).bind(HeadEntry.title(s"${task.title.get} - Tasks"))(using this)
    render(this) {
      heading(1) { text(task.title) {} }

      form(task) { edited ?=>
        label {
          text("Title") {}
          Messages.of(input(_.title) {})
        }
        label {
          text("Note") {}
          Messages.of(textAreaInput(_.note) {})
        }
        label {
          checkboxInput(_.done) {}
          text("Done") {}
        }
        Messages.of(problem)

        // #save
        /** Back to the list, unless somebody else changed the task since this page read it. */
        def finish(change: => Unit): Unit = later:
          try
            change
            Router.back(Pages(_.tasks).path)
          catch case _: StaleAggregate => problem.set("Somebody changed this task in the meantime. Please reload the page.")

        button("Save") { buttonType("submit") }
        button("Delete") {
          buttonType("button")
          onClick(_ => finish(editing.delete()))
        }

        on("submit", EventRule.prevent) { _ => if edited.validate() then finish(editing.save()) }
        // #save
      }
    }
