package com.anjunar.blog.frontend

import com.anjunar.blog.model.Account
import com.anjunar.scalaee.property.{Property, Subscription, computed}
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form.{editable, editable_=, form}
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.Label.label
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.statement.when
import com.anjunar.scalaee.validation.constraints.Size
import org.scalajs.dom
import scala.concurrent.ExecutionContext

/** The one field of an account the authors' editor writes. Its own model: the account's other constraints (the
  * password's hash) are the server's, and the browser never holds them.
  */
@reflect
final class AuthorName {
  @Size(min = 2, max = 80)
  val displayName: Property[Option[String]] = Property(None)
}

/** An administrator's public name, as their posts show it. */
final class AuthorEditor(account: Account, api: BlogApi, saved: Account => Unit)(using ExecutionContext)
    extends ElementComponent {
  val tagName          = "section"
  if (account.link("update").isEmpty) throw new HttpFailure(403)
  private val name     = new AuthorName
  name.displayName.set(account.displayName.get)
  private var baseline = account.displayName.get
  private val id       = account.id.get.toString
  private val actions  = new MetadataSave[Account](
    () => {
      val body = BlogJsonClient.mapper.read[Account](BlogJsonClient.mapper.write(account))
      body.displayName.set(name.displayName.get.map(_.trim).filter(_.nonEmpty))
      api.changing(api.authors(_.save(body, body)))
    },
    value => {
      account.version.set(value.version.get)
      account.displayName.set(value.displayName.get)
      account.links = value.links
      baseline = value.displayName.get
      name.displayName.set(value.displayName.get)
      saved(value)
    }
  )

  override def compose(): Unit = {
    own(Subscription.onClose { actions.dispose() })
    render(this) {
      classes = "catalog-editor"
      LanguageNavigation.protect(actions.busy, name.displayName) {
        actions.busy.get || name.displayName.get != baseline
      }(using this)
      form(name) { mounted ?=>
        ariaLabel = i18n"Author details"
        editable = actions.busy.map(!_)
        mounted.own(actions.fields.observe(values => mounted.setServerViolations(values)))
        on("submit") { event =>
          event.preventDefault()
          mounted.clearErrors()
          if (mounted.validateBindings().isEmpty && mounted.validate()) actions()
        }
        label { AttributeDsl.setAttribute("for", s"author-name-$id"); text(i18n"Public name") {} }
        val control = input(_.displayName) {
          AttributeDsl.setAttribute("id", s"author-name-$id")
          AttributeDsl.setAttribute("aria-describedby", s"author-errors-$id")
        }
        paragraph {
          AttributeDsl.setAttribute("id", s"author-errors-$id"); classes = "field-error";
          text(control.messages.map(_.mkString(", "))) {}
        }
        when(actions.error.map(_.nonEmpty)) {
          paragraph {
            role = "alert"
            text(actions.error.map(value =>
              value match {
                case Some(400) => i18n"Review the public name."
                case Some(409) => i18n"This author changed. Reload before saving again."
                case _         => i18n"The save could not be confirmed. Reload to check the author."
              }
            )) {}
          }
        }
        button(i18n"Save author") {
          buttonType("submit"); disabled = computed { actions.busy() || actions.blocked() }
        }
        when(actions.blocked) {
          button(i18n"Reload authors and tags") {
            buttonType("button")
            onClick(_ => if (Rendering.isBrowser(using this)) dom.window.location.reload())
          }
        }
      }
    }
  }
}
