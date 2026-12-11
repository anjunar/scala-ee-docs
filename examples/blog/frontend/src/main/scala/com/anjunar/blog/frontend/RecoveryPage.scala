package com.anjunar.blog.frontend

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
import com.anjunar.scalaee.ui.forms.Form.{form, editable, editable_=}
import com.anjunar.scalaee.ui.forms.Input.{input, inputType, inputType_=}
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

import scala.concurrent.ExecutionContext
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.property.Subscription

final class RecoveryPage(endpoint: String, token: Option[String], api: BlogApi)(using ExecutionContext)
    extends ElementComponent {
  val tagName = "section"
  private val choosingPassword = endpoint == "confirm" || endpoint == "reset-password"
  private val registering = endpoint == "register" || endpoint == "confirm"
  private val actions = new RecoveryActions(endpoint, token, api)

  override def compose(): Unit = {
    own(Subscription.onClose { actions.dispose() })
    LanguageNavigation.protect(actions.busy, actions.done, actions.fields.email, actions.fields.password) {
      token.nonEmpty || actions.busy.get ||
      (!actions.done.get &&
        (actions.fields.email.get.nonEmpty || actions.fields.password.get.nonEmpty))
    }(using this)
    render(this) {
      classes = "account-page"
      heading(1) {
        text(if (registering) {
          if (choosingPassword) i18n"Confirm your account" else i18n"Create an account"
        } else {
          if (choosingPassword) i18n"Choose a new password" else i18n"Forgot your password?"
        }) {}
      }
      if (choosingPassword && token.isEmpty) {
        paragraph { role = "alert"; text(i18n"Open the link from your email, or request a new one.") {} }
      } else {
        when(actions.error.map(_ != 0)) {
          paragraph {
            role = "alert"
            classes = "form-error"
            text(actions.error.map(code =>
              code match {
                case 400 if choosingPassword => i18n"The link is invalid or has expired. Request a new one."
                case 400                     => i18n"Enter a valid email address."
                case 429                     => i18n"Too many attempts. Please wait a minute before trying again."
                case 403                     => i18n"Your session changed. Please try again."
                case _                       => i18n"The request failed. Please try again."
              }
            )) {}
          }
        }
        when(actions.done.map(!_)) {
          paragraph {
            text(if (choosingPassword) i18n"Use a password with 15 to 128 characters."
            else if (registering) i18n"We will email a link so you can confirm your address and choose a password."
            else i18n"Enter your email address to request a password reset link.") {}
          }
          form(actions.fields) {
            classes = "sign-in-form"
            editable = actions.busy.map(!_)
            on("submit") { event => event.preventDefault(); actions.submit() }
            if (choosingPassword) {
              label {
                text(i18n"New password") {}
                input(_.password) {
                  inputType = "password"
                  autoComplete = "new-password"
                  AttributeDsl.setAttribute("required", "")
                  AttributeDsl.setAttribute("minlength", "15")
                  AttributeDsl.setAttribute("maxlength", "128")
                }
              }
            } else {
              label {
                text(i18n"Email") {}
                input(_.email) {
                  inputType = "email"
                  autoComplete = "email"
                  AttributeDsl.setAttribute("required", "")
                  AttributeDsl.setAttribute("maxlength", "254")
                }
              }
            }
            button(if (choosingPassword) i18n"Save password" else i18n"Send email") {
              buttonType("submit")
              disabled = actions.busy
            }
          }
        }
        when(actions.busy) {
          paragraph { role = "status"; text(i18n"Please wait…") {} }
        }
        when(actions.done) {
          paragraph {
            role = "status"
            text(if (choosingPassword) {
              if (registering) i18n"Your account is ready. You can now sign in."
              else i18n"Your password has been changed. Sign in again on your devices."
            } else i18n"If this address is eligible, an email will arrive shortly. Check your spam folder too.") {}
          }
        }
      }
      if (choosingPassword) paragraph {
        routerLink(if (registering) "/register" else "/forgot-password") {
          text(i18n"Request a new link") {}
        }
      }
      else when(actions.done) {
        button(i18n"Request a new link") {
          buttonType("button"); onClick(_ => actions.requestAgain())
        }
      }
      paragraph { routerLink("/account") { text(i18n"Back to sign in") {} } }
    }
  }
}
