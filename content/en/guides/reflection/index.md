# Reflection

Scala EE Reflection inspects Scala 3 TASTy output during compilation and emits a static runtime registry of class
descriptors — constructors, logical properties, methods, typed annotations, Scala type conformance, and generated
proxies. Because nothing relies on `java.lang.reflect`, the same compiled program runs on HotSpot, GraalVM native
images without reachability JSON, Node.js, and the browser.

## What it is for

Every library in the family discovers your classes through Reflection: CDI locates beans, JSON Mapper and ORM inspect
model properties, Validation reads constraints, and JAX-RS binds REST contracts. Application code rarely invokes the
registry directly — simply enable the sbt plug-in on modules frameworks inspect, and query `Reflection` whenever you
write generic infrastructure of your own.

In Jakarta EE's world, Reflection replaces three runtime mechanisms at once: `java.lang.reflect`, classpath annotation
scanning (Jandex / CDI bean discovery), and runtime bytecode proxy generation (Byte Buddy / Javassist).

## The build

Reflection is an sbt plug-in. A module whose classes are to be described enables it:

```sbt src=guides/project/plugins.sbt#reflection-plugin
addSbtPlugin("com.anjunar" % "sbt-scala-ee-reflection" % "1.1.0")
```

```sbt src=guides/build.sbt#reflection
lazy val reflection = project
  .in(file("reflection"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(libraryDependencies += munit)
```

The plug-in adds `scala-ee-reflection-api` to the compile class path and `scala-ee-reflection-runtime` to the run time
(on Scala.js both to the compile class path, which the linker reads). A Scala.js module enables `ScalaJSPlugin` as
well; nothing else changes. A module that enables CDI's plug-in has Reflection's with it.

`compile` does three things: sbt compiles the sources, the generator reads the compiler's output (the TASTy files) and
writes Scala sources that describe each class, and a second compilation turns those into classes beside yours. At run
time the first use of `Reflection` assembles the registry from every module on the class path. Nothing is registered
by hand.

## Reading a class

The examples on this page use these classes:

```scala src=guides/reflection/src/main/scala/guides/reflection/Model.scala#greeting
final class Greeting(val language: String, var text: String):
  def greet(name: String, punctuation: String = "!"): String = s"$text, $name$punctuation"
```

Everything starts at the object `Reflection`:

```scala src=guides/reflection/src/test/scala/guides/reflection/ReflectionSuite.scala#imports
import com.anjunar.scalaee.reflection.*
```

```scala src=guides/reflection/src/test/scala/guides/reflection/ReflectionSuite.scala#read
val greeting: ClassDescriptor[Greeting] = Reflection.of[Greeting]

val hello = greeting.constructors.head.newInstance("en", "Hello")
val text  = greeting.property("text").flatMap(_.typed[String]).get // Property[Greeting, String]
text.set(hello, "Hi")

val greet = greeting.methodsNamed("greet").head
greet.invoke(hello, "world", "!") // "Hi, world!"
```

| Call | Result |
|---|---|
| `Reflection.of[T]` | the descriptor of `T`'s class; `UnknownTypeException` if it is not described |
| `Reflection.find[T]` | the same as an `Option` |
| `Reflection.ofInstance(value)` | the descriptor of a value's class; for a proxy, the class behind it |
| `Reflection.typeOf[T]` | the type `T` as written at the call site |
| `Reflection.registry` | every described class, with lookups by name and queries by annotation and subtype |

A `ClassDescriptor[T]` has the class's kind and modifiers, its type parameters, super types, constructors, properties,
methods and fields, its annotations and its sealed children. `declared` restricts the members to those the class
declares itself.

An exception that a constructor or method throws arrives as it is, without a wrapper such as
`InvocationTargetException`.

> [!NOTE]
> Reflection's member descriptor is called `Property`, as is the observable value of
> [Scala EE Property](../property/index.md). Code that uses both imports one under another name:
> `import com.anjunar.scalaee.reflection.{Property as MemberProperty, *}`.

## Properties and their order

A *property* unites a `val` or `var` with its getter, its setter and the constructor parameter it comes from.
`get` and `set` read and write it, `typed[V]` gives it its value type.

The order of the properties is part of the API, the same on every platform and from one build to the next: a class's
own properties first, in the order they are written (the constructor's, then the body's), then those of its base
classes and traits, nearest first.

```scala src=guides/reflection/src/main/scala/guides/reflection/Model.scala#order
open class Entity(val id: Long):
  val createdBy: String = "system"
  def label: String     = s"entity $id"

trait Timestamped:
  val created: Long = 0L

class Article(val title: String, val body: String, id: Long) extends Entity(id), Timestamped:
  override def label: String = s"article $title"
```

```scala src=guides/reflection/src/test/scala/guides/reflection/ReflectionSuite.scala#order-result
Reflection.of[Article].declared.properties.map(_.name) // title, body, label
Reflection.of[Article].properties.map(_.name)          // title, body, label, created, id, createdBy
```

A parameterless `def` is a read-only property; a constructor parameter without `val` or `var` is none.

## Annotations

The family's annotations are Scala annotations. An annotation class marked `@reflect` gets typed instances: reading it
gives an object of the annotation's class, with its parameters as fields.

```scala src=guides/reflection/src/main/scala/guides/reflection/Model.scala#annotation
/** A framework's annotation: `@reflect` gives its uses typed instances. */
@reflect final class Table(val name: String = "") extends scala.annotation.StaticAnnotation

@Table("users") final class User(val name: String)
@Table final class Role(val name: String)
```

```scala src=guides/reflection/src/test/scala/guides/reflection/ReflectionSuite.scala#annotations
Reflection.of[User].annotation[Table].map(_.name) // Some("users")
Reflection.registry.annotatedWith[Table].map(_.name) // the classes that carry @Table: Role, User
```

`annotations` is the effective view: the annotations written on the element, then those inherited from base classes,
traits and overridden members. `declaredAnnotations` has only the written ones. An annotation class marked
`@notInherited` is never inherited. Java annotations are not read at all.

## What is described

By default every public class of a module with the plug-in is described. A module can describe less:

```text
reflectionScope   := ReflectionScope.Annotated            // roots and what their signatures reach
reflectionInclude := Seq("com.acme.domain.**")             // * within a segment, ** across
reflectionExclude := Seq("com.acme.domain.internal.**")
```

Under `Annotated` the roots are the classes that carry `@reflect`, an annotation marked `@reflect` (the family marks
its own annotations so, CDI's scopes and Validation's constraints among them) or one that leads to such an annotation
through its own annotations; since 1.1 also a class one of whose members carries one. A root brings with it every class its signatures
name. The family's own builds use `Annotated`, and so do the quickstart and the tutorial: it keeps the metadata small,
which matters most in a native image and in the browser.

A class that no root reaches has no descriptor, and the program learns that only at run time. A library that works on
any class of its users keeps the default.

| Directive | Effect |
|---|---|
| `@reflect` on a class | the class is a root under `Annotated` |
| `@reflect` on an annotation class | its uses get typed instances and make their classes roots |
| `@unreflected` on a class or member | left out, whatever the scope |
| `@arrays` on a class | `newArray` is generated even where no array of it is in a signature |
| `derives PrivateAccess` | the class's private and protected members are described and callable |
| `reflectionAdopt := Seq("com.lib.Model")` | a dependency's classes, described in this module |

## Types

`Reflection.typeOf[T]` and every member's `tpe` are Scala types: applied types, unions, intersections, opaque types,
type parameters with their bounds. Conformance is answered with `Yes`, `No` or `Unknown(reason)`, never with a guess.

```scala src=guides/reflection/src/test/scala/guides/reflection/ReflectionSuite.scala#types
given TypeLookup = Reflection.registry // where conformance finds the classes' parents

val strings = Reflection.typeOf[List[String]]
val things  = Reflection.typeOf[Seq[Any]]
strings.show                    // "List[String]"
strings.conformsTo(things)      // Conformance.Yes
things.conformsTo(strings)      // Conformance.No
```

## Recipes

### Call a method with arguments by name

`invokeWith` and `newInstanceWith` take `Arguments`: positional, by name, or both. A parameter left out takes its
default.

```scala src=guides/reflection/src/test/scala/guides/reflection/ReflectionSuite.scala#named
val greet = greeting.methodsNamed("greet").head
greet.invokeWith(hello, Arguments.named("name" -> "Ann")) // "Hello, Ann!": punctuation keeps its default
```

`resolveMethod(name, arguments)` picks the overload whose parameters accept the arguments. Wrong arguments raise
`ArgumentCountException` or `ArgumentTypeException`.

### Copy a case class with one property changed

```scala src=guides/reflection/src/main/scala/guides/reflection/Model.scala#case-class
final case class Address(street: String, city: String)
```

```scala src=guides/reflection/src/test/scala/guides/reflection/ReflectionSuite.scala#updated
val home   = Address("Main Street 1", "Berlin")
val city   = Reflection.of[Address].property("city").flatMap(_.typed[String]).get
val moved  = city.updated(home, "Hamburg") // Address("Main Street 1", "Hamburg")
```

### Let a framework see private members

Reflection never breaks into a class. A class that wants its private members seen says so, and the code that reads
them is generated inside the class's companion:

```scala src=guides/reflection/src/main/scala/guides/reflection/Model.scala#private
final class Counter derives PrivateAccess:
  private var count: Int = 0
  def increment(): Unit  = count += 1
```

```scala src=guides/reflection/src/test/scala/guides/reflection/ReflectionSuite.scala#private-read
val counter = new Counter
counter.increment()
val count = Reflection.of[Counter].property("count").flatMap(_.typed[Int]).get
count.get(counter) // 1
```

A private member with a framework's annotation in a class without `PrivateAccess` is reported by the build (R117):
no framework would see it.

### Find out what was described and why

`sbt reflectionReport` writes what was described, what was left out and the reason, and the sizes. The generator's
diagnostics have stable codes (`R101` to `R153`, listed in the [reference](../../reference/index.md)):

```text
[reflection] warning R101 src/main/scala/com/acme/Repo.scala:12:7: com.acme.Repo.find is described but not invocable: ...
```

`reflectionStrict := true` makes every warning fail the build. An unreadable TASTy file of the module itself (R111) is
almost always left over by incremental compilation: `clean` repairs it.

### Start faster in a native image

A native image needs no reflection configuration for the registry or for proxies. An application may also have the
registry assembled while the image is built, so that it costs nothing at start-up:

```text
--initialize-at-build-time=com.anjunar.scalaee.reflection,scala
```

This initialises the whole Scala library at build time, which GraalVM refuses where an object made then holds a
`scala.util.Random`, a thread or an open resource. It is the application's choice, not a default. On the JVM, JDK 25's
AOT cache (`-XX:AOTCacheOutput`, then `-XX:AOTCache`) takes about half off a cold start with no setting of
Reflection's.

## What differs from Jakarta EE

- **Build time, not run time.** Classes unseen by the generator do not exist in the registry — you cannot dynamically
  load arbitrary classes from a plugin directory later (a constraint shared by GraalVM native images).
- **Scala's native type model.** Logical properties replace raw fields and bean getters/setters; full Scala types
  (unions, opaque types, applied type parameters) replace `java.lang.reflect.Type`; invocations support default and
  named arguments.
- **Scala annotations exclusively.** Java annotations are ignored; every family annotation is a Scala `StaticAnnotation`
  sharing Jakarta's familiar names.
- **No `setAccessible` backdoors.** Private and protected members remain unreachable unless the class explicitly opts
  in with `derives PrivateAccess`.
- **Unwrapped exceptions.** Exceptions thrown by constructors or methods propagate directly, never wrapped in
  `InvocationTargetException`.
- **Source-generated proxies.** Proxies compile as ordinary Scala classes across every platform, limited to the proxy
  shapes registered during the build.

Framework authors find the rest (discovery queries, proxies and interception, the plug-in's tasks as a contract) in
Reflection's [guide for framework authors](https://github.com/anjunar/scala-ee-reflection/blob/master/docs/guide/framework-authors.md).

<!-- pages: written by docsSync -->

---

[← Guides](../index.md) · [Contents](../../SUMMARY.md) · [Property →](../property/index.md)
