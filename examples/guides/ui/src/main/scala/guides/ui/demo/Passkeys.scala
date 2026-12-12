package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.statement.foreach
import com.anjunar.scalaee.ui.webauthn.WebAuthn

import scala.concurrent.ExecutionContext
// #imports

// #support
final class PasskeySupport extends ElementComponent:
  val tagName = "ul"

  private val lines = Property(Vector("Asking the browser …"))

  override def compose(): Unit =
    given ExecutionContext = environment.executionContext
    render(this) {
      foreach(lines, identity)(line => li { text(line) {} })
      Rendering.afterHydration {                          // only the browser can answer
        for
          device   <- WebAuthn.isUserVerifyingPlatformAuthenticatorAvailable()
          autofill <- WebAuthn.isConditionalMediationAvailable()
        do lines.set(Vector(
          s"Passkeys in this browser: ${answer(WebAuthn.isAvailable)}",
          s"This device can keep one, with its fingerprint or PIN: ${answer(device)}",
          s"Passkeys among the suggestions of a name field: ${answer(autofill)}"
        ))
      }
    }

  private def answer(value: Boolean): String = if value then "yes" else "no"
// #support
