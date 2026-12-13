# Forms

Bind form controls directly to a shared `@reflect` model: user input writes straight into `Property` holders, and your
[Validation](../validation/index.md) constraints run live on every keystroke without duplicating schemas.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Forms.scala#imports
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
```

</details>

The artifact is `scala-ee-ui-browser-forms`, and a model needs Reflection's plug-in, as [the build](index.md#the-build)
shows.

## A model and its form

```scala src=guides/ui/src/main/scala/guides/ui/demo/Forms.scala#profile-model
@reflect final class Profile:
  @NotBlank val name              = Property("")
  @NotBlank @Email val email      = Property("")
  @Min(18) val age                = Property(36)
  val birthday                    = Property(Option.empty[LocalDate])
  val country                     = Property("de")
  @Size(min = 0, max = 80) val about = Property("")
  val newsletter                  = Property(false)
```

[▶ Live example](https://docs.anjunar.com/en/guides/ui/forms#a-model-and-its-form "component: ui/profile")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Forms.scala#profile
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
```

* The model is a class with `@reflect` whose members are [holders](state.md). It is the same class a service takes as its
  entity, so the form, the server and the client agree about what is valid.
* `form(model) { … }` opens the form. `input(_.name)` names the member: the compiler knows whether it exists and of which
  type it is, and an editor can rename it.
* The button of type `submit` fires `submit`. The form has already kept the browser from sending anything itself.
* A control writes as the visitor types. Nothing has to be copied from the form to the model when it is sent.

`mounted` is the form. This is what a handler does with it:

| Member | What it does |
|---|---|
| `validate()` | shows every message, checks the whole model again, and answers whether all is valid |
| `messages` | the messages that belong to no field |
| `setServerViolations(…)` | shows [what the server objected to](#what-the-server-objects-to) |
| `clearErrors()` | takes those away again |
| `resetInteractionState()` | no field counts as touched any more, so no message shows |
| `setModel(other)` | the same form over another object |
| `editable = false` | all controls can be read and not changed; also from a holder |

## The controls

| Control | Binds | Notes |
|---|---|---|
| `input(_.name) { … }` | text, or anything with a [converter](#values-that-are-not-text) | `inputType = "email"`, `"password"`, `"number"`, `"date"` and the browser's other types |
| `textAreaInput(_.about) { … }` | text | |
| `checkboxInput(_.newsletter) { … }` | `Boolean` | stands inside a `label` with its text |
| `selectInput(_.country, options) { … }` | text | options are `SelectOption(value, label)`; the label may be a [message](i18n.md) |
| `comboBox(_.owner) { … }` | any type | [its own page](combo-box.md) |
| `imageCropper(_.picture) { … }` | `Media` | [its own page](image-cropper.md) |
| `subForm`, `arrayForm` | a model in the model, a list of them | [below](#models-inside-a-model) |

All of them have `placeholder`, `editable`, `checks`, and the holders `messages`, `invalid`, `dirtyProperty` and
`focusedProperty`.

`inputContainer("Name") { … }` sets a control between a label, a line and its messages. The label is also the control's
placeholder: it shows inside an empty field and moves above a filled one. The container carries the classes `empty`,
`focus`, `dirty` and `invalid`, which the [styles](styling.md) use. It suits text fields and the combo box. A select or a
checkbox shows no placeholder, so it needs an `ariaLabel` or a `label` of its own.

## When a message shows

A message appears when its field has been changed, or when `validate()` has asked for all. A form just opened shows none,
although the empty name is already invalid.

A field collects its messages from four places, and shows them in this order:

1. the server's violations, until the value changes
2. the model's constraints, checked again whenever a value changes
3. the converter, when the text cannot become a value
4. the checks of the control

The messages of constraints come from Validation in the language of the [page](i18n.md), in English and German out of the
box. `FormSupport` takes more catalogues:

```scala src=guides/ui/src/main/scala/guides/ui/Pieces.scala#form-messages
/** Called in the root component: the forms below it know these messages too. */
def formMessages(catalogs: MessageCatalog*)(using AbstractComponent): Unit =
  val validator = FormSupport.validatorFactory(catalogs*).validator
  FormSupport.context.provide(FormSupport(PropertyResolver(), Some(validator), catalogs))
```

Constraints that compare members, such as `@RequiredWhen` and `@EqualTo`, work as well. The
[Validation guide](../validation/index.md) lists them all.

## Values that are not text

A text field shows text, and the model holds a number, a date or a type of your own. A `Converter` stands between them. It
exists for the number types, `LocalDate`, `LocalTime`, `LocalDateTime`, and for `Option` of each: an empty field is `None`.

While the text means nothing, the field shows the converter's message and the model keeps its last value. In the example
above, try the age: empty the field and look at what is sent.

A type of your own brings its converter along:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/forms#values-that-are-not-text "component: ui/converter")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Forms.scala#converter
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
```

`Converter(to, from)` takes both directions; `Left` is a message. `Converter.text(message)(show)(read)` is the short form
for a `read` that throws.

## Models inside a model

```scala src=guides/ui/src/main/scala/guides/ui/demo/Forms.scala#order-model
@reflect final class Address:
  @NotBlank val street = Property("")
  @NotBlank val city   = Property("")

@reflect final class OrderLine:
  @NotBlank val article = Property("")
  @Min(1) val quantity  = Property(1)

@reflect final class PurchaseOrder:
  val address         = Property(Address())
  @NotEmpty val lines = ListProperty(OrderLine())
```

[▶ Live example](https://docs.anjunar.com/en/guides/ui/forms#models-inside-a-model "component: ui/order")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Forms.scala#order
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
```

* `subForm(_.address) { … }` opens a level of the model. Inside, `_.street` is a member of the address.
* `arrayForm(_.lines) { … }` composes its block once for every element of the list. Adding to the list adds a row, and
  removing an element removes its row; the other rows keep their focus and their state.
* The rows' own control has messages too: here it says that the list must not be empty.
* `fieldSet("shipping") { … }` groups controls without a level of its own.

## Checks of a form

Some rules belong to the form and not to the model. A `Check` is one, and it may ask the server:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/forms#checks-of-a-form "component: ui/nickname")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Forms.scala#checks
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
```

* `Check(message)(invalid)` looks at the value at once. The condition says when the value is wrong.
* `Check.async` answers later, with a message or with `None`. If the value has changed meanwhile, the old answer is dropped.
  The check runs for every value, so wait a moment before you ask a real server.
* `form { … }` without a model is right for a search field or a login. A control is then created by name, and keeps its
  value itself: `field.value.get`.

A check only helps the visitor. The server has to check again, and the constraint that says so stands on its model.

## What the server objects to

[▶ Live example](https://docs.anjunar.com/en/guides/ui/forms#what-the-server-objects-to "component: ui/violations")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Forms.scala#violations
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
```

A `ServerViolation` has a path: the names of the members, and the position in a list. The form finds the control and shows
the message there. A violation with an empty path, or one whose path has no control, belongs to the form and is in
`mounted.messages`. When the visitor changes the field, its message goes.

You rarely build these by hand. The [JSON mapper's](../json-mapper/index.md) problem documents carry the path of every
violation, and the [form session](server-calls.md) hands them to the form.

## Forms by name

`input("email") { … }` binds by name instead of a selector. A form finds the member when it is mounted, and
`mounted.validateBindings()` answers the names that found none, which is worth a test. Use names where the form is generated.
Everywhere else, the selector tells you while you type.

`input("search", standalone = true) { … }` takes no part in the form around it.

<!-- pages: written by docsSync -->

---

[← Testing](testing.md) · [Contents](../../SUMMARY.md) · [Combo box →](combo-box.md)
