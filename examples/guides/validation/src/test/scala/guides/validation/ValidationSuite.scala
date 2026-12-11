package guides.validation

import java.time.LocalDate

import com.anjunar.scalaee.property.path.PropertyPath
import com.anjunar.scalaee.validation.*
// #live-imports
import com.anjunar.scalaee.validation.property.{LiveValidation, PropertyValueAccess}
// #live-imports

class ValidationSuite extends munit.FunSuite:

  test("validate an object"):
    // #validate
    val booking = Booking(
      name = "",
      start = LocalDate.of(2027, 7, 10),
      end = LocalDate.of(2027, 7, 3),
      addresses = List(Address("Main Street 1", "")),
      tags = List("sea", "")
    )
    val violations = ValidatorFactory.default.validator.validate(booking)
    violations.all.map(v => v.path.render -> v.message)
    // name             -> must not be blank
    // end              -> must be greater than start
    // addresses[0].city -> must not be blank
    // tags[1]          -> must not be blank
    // #validate
    assertEquals(
      violations.all.map(v => v.path.render -> v.message).toSet,
      Set(
        "name"              -> "must not be blank",
        "end"               -> "must be greater than start",
        "addresses[0].city" -> "must not be blank",
        "tags[1]"           -> "must not be blank"
      )
    )

  test("a rule over two properties"):
    // #rule-use
    val violations = ValidatorFactory.default.validator.validate(Party(adults = 0, children = 2))
    violations.all.map(_.path.render) // Vector("children")
    // #rule-use
    assertEquals(violations.all.map(_.path.render), Vector("children"))

  test("an own constraint with its messages"):
    // #factory
    val factory = ValidatorFactory.builder
      .messages(ValidationMessages) // the catalog the plug-in generates from ValidationMessages*.properties
      .build()
    val meeting = Meeting("Planning", "Mars/Olympus")
    factory.validator.validate(meeting).all.map(_.message)
    // Vector("must be a time zone such as Europe/Berlin")
    factory.validator.withLocale(LocaleTag("de")).validate(meeting).all.map(_.message)
    // Vector("muss eine Zeitzone wie Europe/Berlin sein")
    // #factory
    assertEquals(factory.validator.validate(meeting).all.map(_.message), Vector("must be a time zone such as Europe/Berlin"))
    assertEquals(
      factory.validator.withLocale(LocaleTag("de")).validate(meeting).all.map(_.message),
      Vector("muss eine Zeitzone wie Europe/Berlin sein")
    )
    val account = factory.validator.validate(Account("Ab"))
    assertEquals(account.all.map(_.path.render).distinct, Vector("login"))

  test("groups"):
    val validator = ValidatorFactory.default.validator
    // #groups-use
    val draft = Article("Spring", teaser = "")
    validator.validate(draft).isEmpty                       // true: the teaser is not checked
    validator.validate(draft, classOf[Publication]).isEmpty // false: publishing needs a teaser
    // #groups-use
    assert(validator.validate(draft).isEmpty)
    assert(!validator.validate(draft, classOf[Publication]).isEmpty)

  test("one property, and a value before it is set"):
    val validator = ValidatorFactory.default.validator
    val booking   = Booking("Summer", LocalDate.of(2027, 7, 1), LocalDate.of(2027, 7, 8), Nil, Nil)
    // #partial
    validator.validateProperty(booking, _.name).isEmpty       // only the name's constraints
    validator.validateValue[Booking](_.name, "").all.size     // 1: "" would not be a valid name
    // #partial
    assert(validator.validateProperty(booking, _.name).isEmpty)
    assertEquals(validator.validateValue[Booking](_.name, "").all.size, 1)

  test("live validation of a form"):
    // #live
    val factory = ValidatorFactory.builder.valueAccess(PropertyValueAccess.default).build()
    val form    = new SignUp
    val live    = LiveValidation(form, factory.validator) // observes the form's properties

    live.messages(_.email).snapshot // Vector("must not be blank")
    form.email.set("ann@")
    live.messages(_.email).snapshot // Vector("must be a well-formed email address")
    form.email.set("ann@example.com")
    live.messages(_.email).snapshot // Vector()
    // #live
    assertEquals(live.messages(_.email).snapshot, Vector())
    form.email.set("")
    assertEquals(live.messages(_.email).snapshot, Vector("must not be blank"))
    form.email.set("ann@")
    assertEquals(live.messages(_.email).snapshot, Vector("must be a well-formed email address"))
    form.email.set("ann@example.com")
    form.name.set("Ann")
    form.interests.add("music")
    assert(live.isValid.get, live.violations.snapshot.toString)
    live.close()

  test("violations by canonical path"):
    val factory = ValidatorFactory.builder.valueAccess(PropertyValueAccess.default).build()
    // #by-path
    val violations = factory.validator.validate(new SignUp)
    violations.at(PropertyPath[SignUp](_.email)).map(_.message) // Vector("must not be blank")
    // #by-path
    assertEquals(violations.at(PropertyPath[SignUp](_.email)).map(_.message), Vector("must not be blank"))
