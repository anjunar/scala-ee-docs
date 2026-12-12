package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaPressed, ariaPressed_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.StyleDsl.*
import com.anjunar.scalaee.ui.html.TextComponent.text
import org.scalajs.dom
// #imports

// #design
/** Switches the design of the whole document, and puts the one before back when it goes away. */
final class DesignDemo extends ElementComponent:
  val tagName = "div"

  private val design = Property("")
  private val scheme = Property("")

  override def compose(): Unit =
    render(this) {
      choice(design, "data-design", Seq("atlas", "flora", "terra", "ember"))
      choice(scheme, "data-color-scheme", Seq("light", "dark"))
    }

  private def choice(chosen: Property[String], attribute: String, values: Seq[String])(using
      AbstractComponent
  ): Unit =
    div {
      classes = "demo-actions"
      values.foreach { value =>
        button(value) {
          ariaPressed = chosen.map(_ == value)
          onClick { _ =>
            if chosen.get.isEmpty then restoreLater(attribute)
            dom.document.documentElement.setAttribute(attribute, value)
            chosen.set(value)
          }
        }
      }
    }

  private def restoreLater(attribute: String): Unit =
    val root   = dom.document.documentElement
    val before = Option(root.getAttribute(attribute))
    own(Subscription.onClose {
      before.fold(root.removeAttribute(attribute))(root.setAttribute(attribute, _))
    })
// #design

// #token
final class TokenDemo extends ElementComponent:
  val tagName = "div"

  private val hue = Property(210)

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        Seq("Blue" -> 210, "Green" -> 150, "Plum" -> 320).foreach { (name, value) =>
          button(name) { onClick(_ => hue.set(value)) }
        }
      }
      div {
        classes = "demo-box"
        style {                             // a token, for this element and what is below it
          css("--color-interactive", hue.map(h => s"hsl($h 60% 35%)"))
          height = "6rem"
        }
        text(hue.map(h => s"hue $h")) {}
      }
    }
// #token
