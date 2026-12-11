package guides.ui

import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.validation.constraints.{Email, NotBlank}

// #form-imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
// #form-imports

// #form
@reflect final class Account:
  @NotBlank val name = Property("")
  @Email val email   = Property("")

final class SignUp(account: Account, done: Account => Unit) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      form(account) { mounted ?=>
        val name  = input(_.name) {}                             // bound to the property, checked as it changes
        val email = input(_.email) {}
        paragraph { text(name.messages.map(_.mkString(" "))) {} } // the property's messages
        paragraph { text(email.messages.map(_.mkString(" "))) {} }
        button("Sign up") { buttonType("submit") }
        on("submit") { _ => if mounted.validate() then done(account) }
      }
    }
// #form
