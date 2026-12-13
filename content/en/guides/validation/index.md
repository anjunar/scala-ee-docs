# Validation

Scala EE Validation enforces Jakarta Validation's constraint model directly on Scala 3 properties — built-in and custom
constraints, composition, groups, cascading, localized messages, and cross-property rules — executing identically on the
JVM, in GraalVM native images, and live in the browser.

## What it is for

Write every invariant once on the shared model class. JSON Mapper validates incoming payloads automatically so REST
resources never touch invalid state, responding with HTTP 400 and RFC 9457 field paths. Scala EE UI forms surface the
identical localized messages on every keystroke before anything hits the wire, and the ORM can verify aggregates before
persisting.

It replaces Jakarta Validation (Hibernate Validator), matching Hibernate Validator 9.1.4's verdicts and English messages
for all built-in constraints.

Two legacy features are omitted by design: method validation and class-level constraints. Multi-field invariants are
modeled as typed *cross-property constraints* attached directly to a target property so violations bind cleanly to the
exact form control that needs fixing.

## The build

```sbt src=guides/project/plugins.sbt#validation-plugin
addSbtPlugin("com.anjunar" % "sbt-scala-ee-validation" % "1.1.0")
```

```sbt src=guides/build.sbt#validation
lazy val validation = project
  .in(file("validation"))
  .enablePlugins(ScalaEeValidationPlugin) // the catalogs and the build check; brings Reflection's plug-in
  .settings(
    validationMessagesPackage := "guides.validation",
    libraryDependencies ++= Seq(
      ee("scala-ee-validation-property"), // constraints on Property's holders, live validation
      munit
    )
  )
```

The plug-in adds `scala-ee-validation`, generates a catalog object from the module's `ValidationMessages*.properties`,
and runs the build check `validationCheck` before `test` and `package`:

```text
[info] V301 - summary: 12 classes described, 7 with constraints; 23 constraints, 2 cross-property, 2 dependencies; 0 errors, 0 warnings
```

The check finds what would otherwise fail at run time: a constraint on a type it cannot check, a cross-property
constraint that names a property the class does not have, a regular expression Scala.js reads differently, a message
key with no text. The plug-in is optional; without it, the library alone validates, and the same problems surface at
the first validation.

| Artifact | What it adds |
|---|---|
| `scala-ee-validation` | the core: constraints, the engine, messages in English and German |
| `scala-ee-validation-property` | constraints on Property's holders, and live validation for forms |
| `scala-ee-validation-time` | `@Past`, `@Future` and the others on `java.time` types, `@DurationMin`, `@DurationMax` |
| `scala-ee-validation-extras` | check digits: `@LuhnCheck`, `@CreditCardNumber`, `@EAN`, `@ISBN`; `@Normalized` on the JVM |
| `scala-ee-validation-cdi` | `Validator` and `ValidatorFactory` as beans, validators with injected dependencies |

## Constraints

```scala src=guides/validation/src/main/scala/guides/validation/Model.scala#imports
import com.anjunar.scalaee.validation.*
import com.anjunar.scalaee.validation.constraints.*
```

```scala src=guides/validation/src/main/scala/guides/validation/Model.scala#booking
final case class Address(@NotBlank street: String, @NotBlank @Size(max = 40) city: String)

final case class Booking(
    @NotBlank @Size(max = 80) name: String,
    @NotNull start: LocalDate,
    @NotNull @GreaterThan("start") end: LocalDate, // a constraint that reads another property
    @Valid addresses: List[Address],               // cascades into each address
    @Each(Array(new NotBlank(), new Size(max = 30))) tags: List[String] // constraints on each element
)
```

```scala src=guides/validation/src/test/scala/guides/validation/ValidationSuite.scala#validate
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
```

A constraint stands on a property: a constructor parameter, a `val`, `var` or `lazy val`, a parameterless `def`, or an
abstract member of a trait, from where it reaches every implementation. `@Valid` cascades into an object or into each
element of a collection; `@Each`, `@EachKey` and `@EachValue` put constraints on the elements, keys and values.

**Absent values.** `null` and `None` pass every constraint except `@NotNull`, `@NotEmpty` and `@NotBlank`. On an
`Option`, `@NotBlank name: Option[String]` means "if present, not blank", and `@NotNull` means `Some`.

**The result.** `Violations` holds the violations in a defined order (`all`), with `isEmpty`, `at(path)`, `byProperty`
and `orThrow()`. A `Violation` has its `path`, its `message`, the message's template and parameters (so that a client
can render it again in another language), and the constraint.

The built-in constraints are Jakarta's (`@NotNull`, `@NotBlank`, `@NotEmpty`, `@Size`, `@Min`, `@Max`, `@DecimalMin`,
`@DecimalMax`, `@Digits`, `@Positive`, `@Negative` and their `OrZero` forms, `@Pattern`, `@Email`, `@AssertTrue`,
`@AssertFalse`, `@Null`), and from Hibernate Validator `@Length`, `@CodePointLength`, `@Range`, `@URL`, `@UUID` and
`@UniqueElements`. The [reference](../../reference/index.md) lists them with their parameters.

## Constraints over several properties

The built-ins that name another property cover comparisons and conditional presence: `@GreaterThan`, `@LessThan`,
`@EqualTo`, `@NotEqualTo`, `@RequiredWhen`, `@NullWhen` and `@BothOrNeither`. The name is checked by the build and
again when the class is first validated.

A rule that needs code is an object that extends `PropertyRule`. It declares the properties it reads, and the
compiler checks their names and types:

```scala src=guides/validation/src/main/scala/guides/validation/Model.scala#rule
/** Children travel with at least one adult: a rule in Scala code, reported on `children`. */
object ChildrenNeedAnAdult extends PropertyRule[Party, Int]:
  private val adults = dependency(_.adults) // checked by the compiler: the name and the type

  def isValid(children: Int, in: Snapshot[Party], context: ConstraintContext): Boolean =
    children == 0 || in(adults) > 0

final case class Party(@Min(0) adults: Int, @Min(0) @Satisfies(ChildrenNeedAnAdult) children: Int)
```

```scala src=guides/validation/src/test/scala/guides/validation/ValidationSuite.scala#rule-use
val violations = ValidatorFactory.default.validator.validate(Party(adults = 0, children = 2))
violations.all.map(_.path.render) // Vector("children")
```

A rule reads only what it declared, through the `Snapshot`; it never sees the object itself. That is what lets live
validation check it again exactly when one of those properties changes. When a dependency is itself invalid, the rule
is skipped by default (`CrossPropertyMode.SkipOnDependencyViolation`).

## Constraints of your own

A constraint is an annotation class marked `@reflect` and `@Constraint`, with a `message` and a `groups` parameter,
and a validator object:

```scala src=guides/validation/src/main/scala/guides/validation/Model.scala#custom
/** A constraint of the application's own: an annotation and its validator. */
@reflect @Constraint(validatedBy = Array(ZoneIdValidator))
final class ValidZoneId(
    val message: String = "{guides.validation.ValidZoneId.message}",
    val groups: Array[Class[?]] = Array()
) extends StaticAnnotation

object ZoneIdValidator extends ConstraintValidator[ValidZoneId, String]:
  def isValid(value: String, constraint: ValidZoneId, context: ConstraintContext): Boolean =
    scala.util.Try(java.time.ZoneId.of(value)).isSuccess

final case class Meeting(@NotBlank title: String, @ValidZoneId zone: String)
```

The validator receives the annotation's instance on every call, so it needs no `initialize`; one that prepares its
attributes once, such as a compiled pattern, extends `PreparingValidator`. A validator sees only present values;
`isValidAbsent` decides about `null` and `None`. A validator with dependencies of its own goes in `validatedByClass`,
and CDI injects it where `scala-ee-validation-cdi` is used.

Several constraints can be composed under one name:

```scala src=guides/validation/src/main/scala/guides/validation/Model.scala#composed
/** Three constraints under one name. */
@reflect @NotBlank @Size(min = 3, max = 20) @Pattern(regexp = "[a-z0-9_]+")
@Constraint(validatedBy = Array())
final class Username(
    val message: String = "{guides.validation.Username.message}",
    val groups: Array[Class[?]] = Array()
) extends StaticAnnotation

final case class Account(@Username login: String)
```

Each failing part reports its own message, unless the class carries `@ReportAsSingleViolation`;
`@OverridesAttribute` passes a parameter on to a part.

## Messages

A message is a template: `{key}` is looked up in the catalogs, `{max}` and the other parameters are filled in, and
there is no expression language. The plug-in turns the module's properties files into a catalog object:

`ValidationMessages.properties`:

```properties src=guides/validation/src/main/resources/ValidationMessages.properties#messages
guides.validation.ValidZoneId.message=must be a time zone such as Europe/Berlin
guides.validation.Username.message=must be 3 to 20 lower-case letters, digits or underscores
```

`ValidationMessages_de.properties`:

```properties src=guides/validation/src/main/resources/ValidationMessages_de.properties#messages-de
guides.validation.ValidZoneId.message=muss eine Zeitzone wie Europe/Berlin sein
guides.validation.Username.message=muss aus 3 bis 20 Kleinbuchstaben, Ziffern oder Unterstrichen bestehen
```

```scala src=guides/validation/src/test/scala/guides/validation/ValidationSuite.scala#factory
val factory = ValidatorFactory.builder
  .messages(ValidationMessages) // the catalog the plug-in generates from ValidationMessages*.properties
  .build()
val meeting = Meeting("Planning", "Mars/Olympus")
factory.validator.validate(meeting).all.map(_.message)
// Vector("must be a time zone such as Europe/Berlin")
factory.validator.withLocale(LocaleTag("de")).validate(meeting).all.map(_.message)
// Vector("muss eine Zeitzone wie Europe/Berlin sein")
```

Catalogs are code, not resources, so they work in the browser and in a native image without configuration. The core
brings English and German for the built-ins; `-time` and `-extras` bring their own (`TimeMessages`,
`ExtrasMessages`), which a factory registers the same way. A `LocaleResolver` chooses the language per call, for
example from a request's `Accept-Language`.

## Groups

A group is a trait. A constraint without `groups` is in `Default`; validating a group validates the groups it extends
too.

```scala src=guides/validation/src/main/scala/guides/validation/Model.scala#groups
/** Validating `Publication` validates `Default` too. */
trait Publication extends Default

final case class Article(
    @NotBlank title: String,
    @NotBlank(groups = Array(classOf[Publication])) teaser: String // only checked when publishing
)
```

```scala src=guides/validation/src/test/scala/guides/validation/ValidationSuite.scala#groups-use
val draft = Article("Spring", teaser = "")
validator.validate(draft).isEmpty                       // true: the teaser is not checked
validator.validate(draft, classOf[Publication]).isEmpty // false: publishing needs a teaser
```

`@GroupSequence` on a group trait validates its groups in order and stops after the first that fails.

## Recipes

### Validate a form as the reader types

A form's model keeps its fields in properties. `LiveValidation` observes them, and gives the messages of each field
as a property a view can bind to. A change checks again only the changed property's constraints and the rules that
read it.

```scala src=guides/validation/src/main/scala/guides/validation/Model.scala#form
/** A form's model: its fields are properties, which live validation observes. */
final class SignUp:
  @NotBlank @Size(max = 40) val name = Property("")
  @Email @NotBlank val email         = Property("")
  @Size(min = 1) val interests       = ListProperty[String]()
```

```scala src=guides/validation/src/test/scala/guides/validation/ValidationSuite.scala#live-imports
import com.anjunar.scalaee.validation.property.{LiveValidation, PropertyValueAccess}
```

```scala src=guides/validation/src/test/scala/guides/validation/ValidationSuite.scala#live
val factory = ValidatorFactory.builder.valueAccess(PropertyValueAccess.default).build()
val form    = new SignUp
val live    = LiveValidation(form, factory.validator) // observes the form's properties

live.messages(_.email).snapshot // Vector("must not be blank")
form.email.set("ann@")
live.messages(_.email).snapshot // Vector("must be a well-formed email address")
form.email.set("ann@example.com")
live.messages(_.email).snapshot // Vector()
```

`PropertyValueAccess` lets the constraints see a holder's value: `@NotBlank` on a `Property[String]` checks the
string, `@Size` on a `ListProperty` its elements. `live.isValid` is a property too. Scala EE UI's forms do this for
you: a form keeps one live validation for its model, and each control shows its property's messages.

### Check one property, or a value before it is set

```scala src=guides/validation/src/test/scala/guides/validation/ValidationSuite.scala#partial
validator.validateProperty(booking, _.name).isEmpty       // only the name's constraints
validator.validateValue[Booking](_.name, "").all.size     // 1: "" would not be a valid name
```

### Find the violations of a property by its path

Every violation carries the property's canonical path beside its rendered one, the same key a policy and the ORM use:

```scala src=guides/validation/src/test/scala/guides/validation/ValidationSuite.scala#by-path
val violations = factory.validator.validate(new SignUp)
violations.at(PropertyPath[SignUp](_.email)).map(_.message) // Vector("must not be blank")
```

### Validate what a REST resource receives

The [JSON mapper](../json-mapper/index.md) validates every object it reads when its builder has a validator
(`scala-ee-json-mapper-validation`), and JAX-RS answers a violation with status 400 and a problem document that lists
each property, its message and its constraint. The [quickstart](../../start/quickstart.md) shows it end to end.

## What differs from Jakarta EE

- **Cross-property rules instead of class-level constraints.** Multi-field invariants attach directly to a specific
  property path so UI forms know where to display them; method validation is omitted.
- **Explicit Scala validators.** Constraints are Scala annotations marked `@reflect` and `@Constraint` pointing directly
  to their validator objects — zero classpath discovery.
- **No Expression Language in messages.** Template parameters substitute cleanly by name without EL injection surface.
- **First-class `Option` semantics.** `None` counts as absent, and constraints on `Option[T]` validate the inner `T`
  when present.
- **Identical browser execution.** Message catalogs compile to Scala code rather than JVM resource bundles, and
  `validationCheck` flags regexes whose semantics diverge under Scala.js.
- **Intentionally omitted:** `payload`, `@ConvertGroup`, `@GroupSequenceProvider`, `@ScriptAssert`, and country-specific
  Hibernate extras.

<!-- pages: written by docsSync -->

---

[← CDI](../cdi/index.md) · [Contents](../../SUMMARY.md) · [JSON Mapper →](../json-mapper/index.md)
