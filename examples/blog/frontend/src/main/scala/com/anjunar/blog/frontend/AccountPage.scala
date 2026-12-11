package com.anjunar.blog.frontend

import com.anjunar.blog.model.SessionState
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.statement.when
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Label.label
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.forms.Form.{form, editable, editable_=}
import com.anjunar.scalaee.ui.forms.Input.{input, inputType, inputType_=}

import scala.concurrent.ExecutionContext
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.property.Subscription

final class AccountPage(initial: Option[SessionState], api: BlogApi, retry: () => Unit)(using
  ExecutionContext
) extends ElementComponent {
  val tagName = "section"
  private val actions = new AccountActions(initial.getOrElse(SessionState("")), api)

  override def compose(): Unit = {
    own(Subscription.onClose { actions.dispose() })
    LanguageNavigation.protect(actions.busy, actions.session, actions.credentials.email, actions.credentials.password) {
      actions.busy.get ||
      (actions.session.get.account.isEmpty &&
        (actions.credentials.email.get.nonEmpty || actions.credentials.password.get.nonEmpty))
    }(using this)
    render(this) {
      classes = "account-page"
      heading(1) { text(i18n"Your account") {} }
      if (initial.isEmpty) {
        paragraph { role = "alert"; text(i18n"Sign-in is unavailable. Please try again.") {} }
        button(i18n"Try again") { buttonType("button"); onClick(_ => retry()) }
      } else {
        when(actions.error.map(_ != 0)) {
          paragraph {
            classes = "form-error"
            role = "alert"
            text(actions.error.map(code =>
              code match {
                case 401       => i18n"Invalid email or password."
                case 429       => i18n"Too many attempts. Please wait a minute before trying again."
                case 403 | 409 => i18n"Your session changed. Reload this page before trying again."
                case _         => i18n"The request failed. Please try again."
              }
            )) {}
          }
        }
        when(actions.session.map(_.account.isEmpty)) {
          paragraph { text(i18n"Sign in with your email and password.") {} }
          paragraph { routerLink("/register") { text(i18n"Create an account") {} } }
          paragraph { routerLink("/forgot-password") { text(i18n"Forgot your password?") {} } }
          form(actions.credentials) {
            classes = "sign-in-form"
            editable = actions.busy.map(!_)
            on("submit") { event => event.preventDefault(); actions.signIn() }
            label {
              text(i18n"Email") {}
              input(_.email) {
                inputType = "email"
                autoComplete = "username"
                AttributeDsl.setAttribute("required", "")
                AttributeDsl.setAttribute("maxlength", "254")
              }
            }
            label {
              text(i18n"Password") {}
              input(_.password) {
                inputType = "password"
                autoComplete = "current-password"
                AttributeDsl.setAttribute("required", "")
                AttributeDsl.setAttribute("maxlength", "128")
              }
            }
            button(i18n"Sign in") {
              buttonType("submit")
              disabled = actions.busy
            }
          }
        }
        when(actions.session.map(_.account.nonEmpty)) {
          paragraph { text(i18n"Signed in as") {} }
          paragraph {
            classes = "account-email"
            text(actions.session.map(_.account.map(_.email.get).getOrElse(""))) {}
          }
          paragraph {
            text(actions.session.map(state =>
              if (state.account.exists(_.administrator)) i18n"Administrator" else i18n"Reader"
            )) {}
          }
          when(actions.session.map(_.links.exists(_.rel == "editorial"))) {
            paragraph { routerLink("/editorial") { text(i18n"Open editorial") {} } }
          }
          button(i18n"Sign out") {
            buttonType("button")
            disabled = actions.busy
            onClick(_ => actions.signOut())
          }
        }
        when(actions.busy) {
          paragraph { role = "status"; text(i18n"Please wait…") {} }
        }
      }
    }
  }
}
