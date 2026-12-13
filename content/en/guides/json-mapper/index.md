# JSON Mapper

Scala EE JSON Mapper binds Reflection-described models to JSON across the JVM, native images, and the browser —
supporting per-call typed views, two-phase merges into existing objects, full multi-error collection, and mandatory
per-property access control.

## What it is for

REST endpoints parse JSON updates into existing entities and serialize caller-appropriate projections; browser forms
diff edits and map server problem responses back to individual inputs. JSON Mapper handles both ends with identical
semantics and identical wire output across every platform.

It takes the place of Jakarta JSON Binding (Yasson) and Jackson, focusing on the workflows enterprise code usually ends
up hand-rolling: merging partial documents *into* live `Property` models, choosing projection views per call without DTO
clones, and enforcing field-level authorization automatically.

## The build

```sbt src=guides/build.sbt#json-mapper
lazy val jsonMapper = project
  .in(file("json-mapper"))
  .enablePlugins(ScalaEeReflectionPlugin) // describes the model classes the mapper binds
  .settings(
    libraryDependencies ++= Seq(
      ee("scala-ee-json-mapper"),            // the mapper, and scala-ee-json: the JSON tree, reader and writer
      ee("scala-ee-json-mapper-time"),       // codecs for java.time
      ee("scala-ee-json-mapper-validation"), // validates what a document writes into or creates
      ee("scala-ee-json-mapper-policy"),     // the Property Policy as the access control
      munit
    )
  )
```

| Artifact | What it adds |
|---|---|
| `scala-ee-json` | the JSON tree, a strict reader and the writer; depends on the Scala library only |
| `scala-ee-json-mapper` | the mapper |
| `scala-ee-json-mapper-time` | codecs for `java.time` |
| `scala-ee-json-mapper-validation` | Scala EE Validation for every object a document writes into or creates |
| `scala-ee-json-mapper-policy` | the [Property Policy](../property/policy.md) as the mapper's access control |
| `scala-ee-json-mapper-cdi` | the mapper as a CDI bean, built from beans |
| `scala-ee-json-mapper-validation-cdi` | the validator from Validation's factory bean, with JSON names |
| `scala-ee-json-mapper-policy-cdi` | the request's policy session as the mapper bean's access control |

## A mapper

A mapper is built once and shared: it is immutable and safe between threads. The builder refuses to build one that
names no access control. A client names `AccessControl.permitAll`; a server names its policy.

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#test-imports
import com.anjunar.scalaee.json.Json
import com.anjunar.scalaee.json.mapper.*
import com.anjunar.scalaee.json.mapper.spi.AccessControl
import com.anjunar.scalaee.property.path.each
```

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#mapper
val mapper = JsonMapper.builder
  .access(AccessControl.permitAll) // a client's choice; a server names its policy (see below)
  .javaTime()                      // the codecs of java.time, from -time
  .build()
```

What it binds comes from Reflection's descriptions: the public state of a class, a property's holder or a plain field.
Three annotations change that: `@JsonId` marks the identity, `@JsonProperty` renames a member, `@JsonIgnore` leaves one
out, on output, on input or both.

```scala src=guides/json-mapper/src/main/scala/guides/json/Model.scala#imports
import com.anjunar.scalaee.json.mapper.annotation.*
import com.anjunar.scalaee.property.*
```

```scala src=guides/json-mapper/src/main/scala/guides/json/Model.scala#model
final class Address:
  val street = Property("")
  val city   = Property("")

final class Customer:
  @JsonId val id     = Property(UUID.randomUUID()) // the identity: always written, matches objects on input
  @NotBlank val name = Property("")
  @Email val email   = Property("")
  val home           = Property(Address())
  val tags           = ListProperty[String]()
  val version        = Property(0L)
  val label: ReadOnlyProperty[String] = computed(s"${name()} <${email()}>") // written, never read back
```

```scala src=guides/json-mapper/src/main/scala/guides/json/Model.scala#constructor
/** A class of constructor `var`s with defaults, as a browser's model often is. */
final class Person(
    @JsonId var id: UUID = UUID.randomUUID(),
    var name: String = "",
    var born: Option[LocalDate] = None,                 // java.time: the module -time
    @JsonProperty("e_mail") var email: Option[String] = None,
    @JsonIgnore var secret: String = ""                 // neither written nor read
)
```

A value is a string, a number, a boolean, a `UUID`, an enum, an `Option`, a collection, a map, a described class,
`BigDecimal`, `BigInteger`, `URI`, `Optional` or an array. A value of another type needs a codec on the builder
(`codec[T](...)`). A class the mapper cannot bind fails with a `BindingException` that says why, when the mapper
first meets it or at `preload`, which a server calls at startup.

## Writing, with a view

`write` gives a `Json` tree; `render` gives its text. A view selects what is written; without one, everything bound
is. The identity, and the type key at a position that holds subclasses, are always written.

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#write
mapper.write(c).render                                       // everything bound, the computed label too
mapper.write(c, View[Customer](_.name, _.home.get.city)).render
// {"id":"…","name":"Ada","home":{"city":"Berlin"}}
```

A view is a set of typed paths, checked by the compiler. `each` steps into a collection. A view can be mounted below
a position, the way an entity graph has subgraphs, and the builder can name views and give a class a default:

```scala src=guides/json-mapper/src/main/scala/guides/json/Model.scala#blog
final class User:
  @JsonId val id = Property(UUID.randomUUID())
  val nickName   = Property("")
  val email      = Property("")
  val password   = Property("")

final class Tag:
  @JsonId val id = Property(UUID.randomUUID())
  val label      = Property("")

final class Post:
  @JsonId val id = Property(UUID.randomUUID())
  val author     = Property[Option[User]](None)
  val title      = Property("")
  val text       = Property("")
  val tags       = ListProperty[Tag]()
```

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#views
object Views:
  val summary = View[User](_.nickName)
  val list    = View[Post](_.title).mount(_.author, summary).mount(_.tags.each, View[Tag](_.label))
  val full    = list ++ View[Post](_.text)

val blog = JsonMapper.builder
  .access(AccessControl.permitAll)
  .view("Post.full", Views.full) // a name for what names a view at run time
  .defaultView(Views.list)       // for the calls that name none
  .build()
```

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#views-use
blog.write(post).render
// {"id":"…","author":{"id":"…","nickName":"ann"},"title":"Spring","tags":[]}
blog.write(post, blog.view[Post]("Post.full")) // the text too
```

A view restricts input as it restricts output: a key the view does not select is not read.

## Reading

`read` builds a new object. Keys that are missing keep the constructor's defaults.

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#read
val person = mapper.read[Person](Json.parse("""{"name":"Grace","born":"1906-12-09","e_mail":"grace@example.org"}"""))
(person.name, person.born, person.email) // ("Grace", Some(1906-12-09), Some("grace@example.org"))
```

Reading into an existing object runs in two phases. `prepare` reads the document against the target and plans every
change without writing; `apply` writes the plan in one batch. Between the two, the application may look at the plan.

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#merge
val change = mapper.prepare(Json.parse("""{"name":"Ada L.","tags":["vip"]}"""), c)
change.ok                      // true: no problems
change.changes.map(_.pathText) // Vector("/name", "/tags")
c.name.get                     // "Ada": nothing is written before apply
change.apply()                 // now c is changed, each property notified once
```

`merge(json, target)` is `prepare(...).orThrow().apply()`. A holder keeps its identity, and a list holder is changed in
place, so whatever observes the model sees one change per property. Merging what was just written plans nothing:

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#merge-same
mapper.prepare(mapper.write(c), c).isEmpty // true: what was just written changes nothing
```

An object with an `@JsonId` that a document names is looked up through the mapper's `EntityResolver`, all of them in
rounds, never one by one; the ORM brings a resolver that loads them. A call holds one object per class and identity.

## Problems

A value of the wrong form is a problem; a key the class does not bind is ignored and noted. All of them are collected,
with their paths, so a client learns everything wrong with a document at once.

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#problems
val wrong = mapper.prepare(Json.parse("""{"name":7,"nope":1}"""), c)
wrong.problems.all.map(p => p.pathText -> p.code) // Vector("/name" -> "type-mismatch")
wrong.notes.map(n => n.pathText -> n.code)        // Vector("/nope" -> "unknown-property"): ignored, noted
wrong.problems.toJson                              // the answer a REST resource sends
```

`InputRules.strict` makes every refusal a problem, for tools and tests:

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#strict
val strict = mapper.prepare(Json.parse("""{"nope":1}"""), c, View.all[Customer], MergeOptions().withRules(InputRules.strict))
strict.problems.all.map(_.code) // Vector("unknown-property"): every refusal a problem
```

Every problem carries the parameters its message is made of, so a client can write its own text. The mapper brings
English and German messages:

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#messages
val german = JsonMapper.builder.access(AccessControl.permitAll).messages(ProblemMessages.german).build()
german.prepare(Json.parse("""{"name":7}"""), c).problems.all.head.message // "Erwartet: eine Zeichenkette, gefunden: 7"
wrong.problems.all.head.parameters // Map("expected" -> "string", "found" -> "number", "value" -> "7")
```

## Validation

With `-validation`, the mapper validates every object a document writes into or creates, before anything is written.
A violation is a problem with the code `constraint`, at the JSON name of its property.

```scala src=guides/json-mapper/src/test/scala/guides/json/IntegrationSuite.scala#validation-imports
import com.anjunar.scalaee.json.mapper.validation.* // validation(factory), forMapper
import com.anjunar.scalaee.validation.ValidatorFactory
```

```scala src=guides/json-mapper/src/test/scala/guides/json/IntegrationSuite.scala#validation
val builder = JsonMapper.builder.access(AccessControl.permitAll)
val factory = ValidatorFactory.builder.forMapper(builder).build() // JSON names in paths, holders as values
val mapper  = builder.validation(factory).build()

val ada    = Customer(); ada.name.set("Ada")
val change = mapper.prepare(Json.parse("""{"name":"","email":"ann@"}"""), ada)
change.problems.all.map(p => p.pathText -> p.code)
// Vector("/name" -> "constraint", "/email" -> "constraint")
```

On an existing object, the mapper checks the properties the document changes and the cross-property constraints that
read them; stored data that is invalid does not block an unrelated change. A new object is checked whole:

```scala src=guides/json-mapper/src/test/scala/guides/json/IntegrationSuite.scala#validation-new
mapper.prepareNew[Customer](Json.parse("""{"email":"ann@example.com"}""")).problems.all.map(_.pathText)
// Vector("/name"): a new object is checked whole
```

The [Validation guide](../validation/index.md) has the constraints.

## Only what the caller may see

The access control is asked about every property the mapper writes or reads. With `-policy`, the Property Policy
answers: one policy for the application, one session for each caller.

```scala src=guides/json-mapper/src/main/scala/guides/json/Rules.scala#rules
object Rules:
  val users = rules[User] { u =>
    ownedBy(u.id)
    readable(u.id)
    readable(u.nickName); writable(u.nickName, owner)
    readable(u.email, owner); writable(u.email, owner)
    writable(u.password, owner) // written by its owner, read by nobody: never in a document
  }

  val posts = rules[Post] { p =>
    ownedBy(p.author.get.get.id)
    default(read = everyone, write = owner)
  }

  val tags = rules[Tag] { t =>
    default(read = everyone, write = nobody)
  }
```

```scala src=guides/json-mapper/src/test/scala/guides/json/IntegrationSuite.scala#policy-imports
import com.anjunar.scalaee.json.mapper.policy.PolicyAccess
```

```scala src=guides/json-mapper/src/test/scala/guides/json/IntegrationSuite.scala#policy
val properties = PropertyResolver() // one resolver for the mapper and the policy
val policy     = Policy.build(properties, Access)(Rules.users, Rules.posts, Rules.tags)
val mapper     = JsonMapper.builder.access(AccessControl.permitAll).properties(properties).build()
mapper.preload(Reflection.of[User], Reflection.of[Post], Reflection.of[Tag])
PolicyAccess.check(policy, mapper) // at startup: the same resolver, every bound class covered

def as(caller: Caller): JsonMapper = mapper.withAccess(PolicyAccess(policy.session(caller), mapper))
```

```scala src=guides/json-mapper/src/test/scala/guides/json/IntegrationSuite.scala#policy-use
as(Caller(Some(bob.id.get))).write(ann).render // {"id":"…","nickName":"ann"}
as(Caller(Some(ann.id.get))).write(ann).render // {"id":"…","nickName":"ann","email":"ann@example.com"}

val change = as(Caller(Some(bob.id.get))).prepare(Json.parse("""{"nickName":"bob was here"}"""), ann)
change.notes.map(n => n.pathText -> n.code) // Vector("/nickName" -> "denied"): ignored, noted
```

What a caller may not read is left out; what a caller may not write is ignored and noted, or a problem under strict
rules. A view stays what it was: the same view gives each caller the part of it they may see. Before a call, the mapper
lets the session load the facts the call's decisions will read, such as an owner's sharing choices, all at once.

Under CDI, `scala-ee-json-mapper-policy-cdi` does the wiring: the mapper bean's access control is the request's policy
session, and `PolicyAccess.check` runs when the deployment is validated.

## Recipes

### Send only what changed in a form

`track` takes the model's document as a baseline; `changes` is what differs now, as a document the server merges as it
would the whole one.

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#track
val tracked = mapper.track(c, View.all[Customer], always = View[Customer](_.version))
c.name.set("Ada L.")
tracked.changes.render // {"id":"…","name":"Ada L.","version":0}: the identity, `always`, what differs
c.name.set("Ada")
tracked.isChanged      // false: written back is no change
```

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#track-send
mapper.merge(tracked.changes, server, View.all[Customer]) // on the server: read as the whole document would be
tracked.reset()                                           // the answer merged: the new baseline
```

Nothing is registered, so nothing needs disposing. A list, set or map in which anything differs is sent whole. Ask
`isChanged`, not whether `changes` is empty: the identity and `always` are in every difference.

### Grey out what the caller may not change

A write option adds to every object the JSON names the caller may write on it. Input ignores it; the server's access
control still decides.

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#access-field
mapper.write(c, View[Customer](_.name, _.label), WriteOptions().withAccess(true)).render
// {"id":"…","name":"Ada","label":"Ada <>","$access":["name"]}
```

### Rename a member of a class you cannot annotate

```scala src=guides/json-mapper/src/main/scala/guides/json/Model.scala#library
/** Stands in for a class of a library, which one cannot annotate. */
final case class Link(rel: String, href: String, cacheKey: String = "")
```

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#bind
val links = JsonMapper.builder
  .access(AccessControl.permitAll)
  .bind[Link](_.name(_.href, "url").ignore(_.cacheKey))
  .build()
links.write(Link("self", "/posts/1", "a1b2")).render // {"rel":"self","url":"/posts/1"}
```

The rules hold for the class and its subclasses; the builder's name wins over an annotation's.

### Check a document now, apply it later

A `Patch[T]` is a typed partial document, bound without a target:

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#patch
val patch = mapper.patch[Customer](Json.parse("""{"email":"ada@example.com"}""")) // checked now, applied later
mapper.prepare(patch, c).orThrow().apply()
```

### Describe the documents with JSON Schema

```scala src=guides/json-mapper/src/test/scala/guides/json/MapperSuite.scala#schema
mapper.schema[Person](View.all[Person], SchemaFor.Create) // JSON Schema of what a create accepts
```

`SchemaFor` is `Output`, `Create` or `Update`; with `-validation` the schema carries the constraints.

### Point at another aggregate

A reference such as the ORM's `Ref[T]` is written as `{"id": …}`, and only where the view continues through it, the
target itself; a document never changes the target through a reference. The [ORM guide](../orm/index.md) shows it with
its entities.

## What differs from Jakarta EE

- **Build-time descriptors, zero runtime reflection.** Bound types are fixed at compile time, running identically in
  GraalVM native images and the browser with zero configuration.
- **First-class per-call views.** Replace `@JsonbTransient` and `@JsonView` with compiler-checked `View` paths — render
  the exact same entity as a list summary, a detail response, or a creation payload.
- **Two-phase merge into existing instances.** `prepare` inspects and validates changes before `apply` mutates the
  target in one `Property.batch`; JSON-B only constructs fresh objects.
- **Complete error collection.** Every type mismatch, unknown field, and constraint violation returns together with
  paths, codes, and template parameters instead of aborting on the first exception.
- **Mandatory access control.** Every mapper requires an explicit `AccessControl` (`permitAll` on clients,
  `PolicyAccess` on servers) consulted on every property read or write.
- **Strict built-in JSON tree (`scala-ee-json`).** Replaces JSON-P with a strict parser that rejects duplicate keys and
  excessive nesting depth, preserving raw number text so 64-bit identifiers never lose precision in JavaScript.
- **Public members only.** Private fields and annotations on private members are never bound.

<!-- pages: written by docsSync -->

---

[← Validation](../validation/index.md) · [Contents](../../SUMMARY.md) · [Servlet →](../servlet/index.md)
