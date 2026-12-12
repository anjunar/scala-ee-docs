package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{ListProperty, Property, computed}
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.ui.component.{AbstractComponent, UiThread}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.{Check, Converter, Form, SelectOption, ServerViolation}
import com.anjunar.scalaee.ui.forms.ArrayForm.arrayForm
import com.anjunar.scalaee.ui.forms.CheckboxInput.checkboxInput
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.{checks, input, inputType, inputType_=}
import com.anjunar.scalaee.ui.forms.InputContainer.inputContainer
import com.anjunar.scalaee.ui.forms.SelectInput.selectInput
import com.anjunar.scalaee.ui.forms.SubForm.subForm
import com.anjunar.scalaee.ui.forms.TextAreaInput.textAreaInput
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.i18n.{RuntimeMessage, i18n}
import com.anjunar.scalaee.validation.constraints.{Email, Min, NotBlank, NotEmpty, Size}

import java.time.LocalDate
import scala.concurrent.{Future, Promise}
import scala.concurrent.duration.*
// #imports

import com.anjunar.scalaee.ui.html.Label.label

// #profile-model
@reflect final class Profile:
  @NotBlank val name              = Property("")
  @NotBlank @Email val email      = Property("")
  @Min(18) val age                = Property(36)
  val birthday                    = Property(Option.empty[LocalDate])
  val country                     = Property("de")
  @Size(min = 0, max = 80) val about = Property("")
  val newsletter                  = Property(false)
// #profile-model

// #profile
final class ProfileDemo extends ElementComponent:
  val tagName = "div"

  private val profile = Profile()
  private val sent    = Property("Nothing sent yet.")

  override def compose(): Unit =
    render(this) {
      val countries = Seq(SelectOption("de", "Germany"), SelectOption("fr", "France"))
      form(profile) { mounted ?=>
        classes = "demo-form"
        inputContainer("Name") { input(_.name) {} }
        inputContainer("E-mail") { input(_.email) { inputType = "email" } }
        inputContainer("Age") { input(_.age) { inputType = "number" } }
        inputContainer("Birthday") { input(_.birthday) { inputType = "date" } }
        inputContainer("About you") { textAreaInput(_.about) {} }
        selectInput(_.country, countries) {
          ariaLabel = "Country"
        }
        label {
          checkboxInput(_.newsletter) {}
          text(" Send me the newsletter") {}
        }
        div {
          classes = "demo-actions"
          button("Send") { buttonType("submit") }
          button("Untouched again") {
            buttonType("button")
            onClick(_ => mounted.resetInteractionState())
          }
        }
        on("submit") { _ =>
          import profile.*
          sent.set(
            if mounted.validate() then s"Sent: ${name.get}, ${age.get}, ${country.get}"
            else "Please correct the marked fields."
          )
        }
      }
      paragraph { classes = "demo-result"; text(sent) {} }
    }
// #profile

// #order-model
@reflect final class Address:
  @NotBlank val street = Property("")
  @NotBlank val city   = Property("")

@reflect final class OrderLine:
  @NotBlank val article = Property("")
  @Min(1) val quantity  = Property(1)

@reflect final class PurchaseOrder:
  val address         = Property(Address())
  @NotEmpty val lines = ListProperty(OrderLine())
// #order-model

// #order
final class OrderDemo extends ElementComponent:
  val tagName = "div"

  private val order = PurchaseOrder()
  private val state = Property("")

  override def compose(): Unit =
    render(this) {
      form(order) { mounted ?=>
        classes = "demo-form"
        subForm(_.address) {                               // a model in the model
          inputContainer("Street") { input(_.street) {} }
          inputContainer("City") { input(_.city) {} }
        }
        val rows = arrayForm(_.lines) { row ?=>     // the block once per line, over the line
          classes = "demo-row"
          inputContainer("Article") { input(_.article) {} }
          inputContainer("Quantity") { input(_.quantity) { inputType = "number" } }
          button("Remove") {
            buttonType("button")
            onClick(_ => order.lines.remove(row.value.get))
          }
        }
        paragraph { classes = "demo-error"; text(rows.messages.map(_.mkString(" "))) {} }
        div {
          classes = "demo-actions"
          button("One more line") {
            buttonType("button")
            onClick(_ => order.lines.add(OrderLine()))     // the form follows the model
          }
          button("Order") { buttonType("submit") }
        }
        on("submit") { _ =>
          state.set(if mounted.validate() then "Ordered." else "Something is missing.")
        }
      }
      paragraph {
        classes = "demo-result"
        text(computed(s"${order.lines().size} lines. ${state()}")) {}
      }
    }
// #order

// #checks
final class NicknameDemo extends ElementComponent:
  val tagName = "div"

  private val taken = Set("ada", "grace")

  override def compose(): Unit =
    render(this) {
      form { (mounted: Form[Any]) ?=>        // without a model: the controls keep the values
        classes = "demo-form"
        inputContainer("Nickname") {
          input("nickname") {
            checks.add(Check(i18n"At least three letters")(_.length < 3))
            checks.add(Check.async(isTaken))
          }
        }
        button("Choose") { buttonType("submit") }
        on("submit")(_ => mounted.validate())
      }
    }

  /** Stands for a question to the server. An answer for an older value is dropped. */
  private def isTaken(name: String): Future[Option[RuntimeMessage]] =
    val answer = Promise[Option[RuntimeMessage]]()
    UiThread.schedule(400.millis) {
      answer.success(Option.when(taken(name.toLowerCase))(i18n"$name is already taken"))
    }(using this)
    answer.future
// #checks

// #violations
@reflect final class Registration:
  @NotBlank val email = Property("ada@example.org")

final class ViolationsDemo extends ElementComponent:
  val tagName = "div"

  private val registration = Registration()
  private val sending      = Property(false)

  override def compose(): Unit =
    render(this) {
      form(registration) { mounted ?=>
        classes = "demo-form"
        inputContainer("E-mail") { input(_.email) {} }
        paragraph { classes = "demo-error"; text(mounted.messages.map(_.mkString(" "))) {} }
        button(sending.map(if _ then "Registering …" else "Register")) {
          buttonType("submit")
          disabled = sending
        }
        on("submit") { _ =>
          if mounted.validate() then
            sending.set(true)
            UiThread.schedule(500.millis) {                // the server's answer
              sending.set(false)
              mounted.setServerViolations(Seq(
                // for a field
                ServerViolation(Seq("email"), "This address is registered already."),
                ServerViolation(Seq(), "Nothing was saved.")                  // for the form
              ))
            }(using this)
        }
      }
    }
// #violations

// #converter
final case class Cents(value: Long)

object Cents:
  /** 12.50 in the field, 1250 in the model. */
  given Converter[Cents, String] = Converter(
    cents => f"${cents.value / 100}%d.${cents.value % 100}%02d",
    entered =>
      entered.trim.replace(',', '.').toDoubleOption
        .map(amount => Cents(math.round(amount * 100)))
        .toRight(i18n"Enter an amount, such as 12.50")
  )

@reflect final class Offer:
  val price = Property(Cents(1250))

final class ConverterDemo extends ElementComponent:
  val tagName = "div"

  private val offer = Offer()

  override def compose(): Unit =
    render(this) {
      form(offer) { inputContainer("Price") { input(_.price) {} } }
      paragraph {
        classes = "demo-result"
        text(offer.price.map(price => s"the model holds $price")) {}
      }
    }
// #converter
