# Property

Scala EE Property provides fine-grained observable state: scalars, lists, sets, and maps that notify subscribers with
exact change steps, lazy `computed` derivations, bindings, and coalesced batches. Modeling domain fields as properties
gives UI forms, Validation, JSON Mapper, and ORM one shared view of every mutation.

## What it is for

Instead of plain `var`s, domain classes store mutable state inside `Property` holders:

```scala src=guides/property/src/main/scala/guides/property/Model.scala#model
/** A model whose state lives in properties: a form binds to them, the JSON mapper and the ORM read and write them. */
final class Address:
  val street = Property("")
  val city   = Property("")

final class Customer:
  val name      = Property("")
  val addresses = ListProperty[Address]()
  val tags      = SetProperty[String]()
  def label: String = s"customer ${name.get}"
```

A [Scala EE UI](../ui/index.md) form binds an input directly to `name`, updating every observer immediately as the user
types. The ORM tracks granular list diffs on `addresses` to determine exact inserts and deletes. JSON Mapper merges an
incoming payload into an existing `Customer`, firing notifications only for fields that actually changed.

Three companion modules extend the core: the *resolution engine* exposes a class's members as logical properties for
frameworks; *paths* address nested fields via compiler-checked lambdas; and the *policy* declares who may read and write
each property ([The Property Policy](policy.md)).

It occupies the role of JavaBeans property-change listeners and JavaFX properties, while depending solely on the Scala
standard library.

## The build

```sbt src=guides/build.sbt#property
lazy val property = project
  .in(file("property"))
  .enablePlugins(ScalaEeReflectionPlugin) // the resolution engine, paths and the policy read the model through it
  .settings(
    libraryDependencies ++= Seq(
      ee("scala-ee-property"),            // the core: properties, collections, derived values
      ee("scala-ee-property-resolution"), // logical properties of a described class
      ee("scala-ee-property-path"),       // typed paths through a model
      ee("scala-ee-property-policy"),     // who may read and write which property
      munit
    )
  )
```

The core alone needs no plug-in; the resolution engine, the paths and the policy read the model through
[Reflection](../reflection/index.md). Every artifact is published for the JVM and Scala.js; `scala-ee-property-javafx`
connects properties to JavaFX's controls.

## Properties and listeners

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#imports
import com.anjunar.scalaee.property.*
```

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#scalar
val name = Property("Ann")
val sub  = name.onChange((before, after) => println(s"$before -> $after"))
name.set("Bob")            // prints "Ann -> Bob"
name.set("Bob")            // equal: prints nothing
name.modify(_.toUpperCase) // prints "Bob -> BOB"
sub.close()                // the listener is never called again
```

A write that is equal to the current value is no change. Equality is `==` by default (`Equality.natural`, with `NaN`
equal to `NaN`); `Property(value, Equality.reference)` compares by identity, `Equality.never` makes every write a
change.

| Method | Called |
|---|---|
| `onChange((old, now) => …)` | after each change, with the value this listener saw last and the value now |
| `observe(value => …)` | at once with the current value, then with each new value |
| `onInvalidate(() => …)` | when the value may have changed, without computing it |

Each returns a `Subscription`. Close it when the listener's owner goes away; a `Subscriptions` group closes its members
together:

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#subscriptions
val subscriptions = Subscriptions()
subscriptions += name.observe(value => render(value)) // at once with "Ann", then with each new value
subscriptions += age.onChange((_, _) => validate())
// later, when the owner goes away:
subscriptions.close()
```

**When listeners run.** The value is stored first, and the listeners run before `set` returns. A write that a listener
makes is queued, not nested: it takes effect at once, and its listeners run after the current listener returns. A
listener that throws does not stop the others; the write that started the delivery throws its exception afterwards.

`ReadOnlyProperty[T]` is the type to expose where others may read and observe a value but not write it.

## Derived values

`computed { … }` derives a value from other properties. Inside the body, `p()` reads a property and records it as a
dependency. The value is computed when it is first read, then cached; a listener hears of it only when the result
changes.

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#computed
val first = Property("Ann")
val last  = Property("Lee")
val full  = computed { s"${first()} ${last()}" } // first() reads and records a dependency
full.get                                         // "Ann Lee"
full.onChange((_, now) => println(now))
first.set("Bo")                                  // prints "Bo Lee"
```

> [!WARNING]
> `p.get` inside `computed` compiles, but it is an untracked read: the derived value is not computed again when `p`
> changes. The same holds for `list.size` and the other read methods; the tracked forms are `p()` and `list().size`.
> `p()` outside `computed` does not compile.

A derived value that nothing observes holds no subscription on its sources, so it can be collected without them; it
checks its sources when it is read. `p.map(f)` is `computed { f(p()) }`.

## Batches

`Property.batch { … }` holds every listener back until the outermost batch ends. The listeners then run once, with the
net change: a value written back to what it was is no change.

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#batch
Property.batch {
  first.set("Cy")
  last.set("Moe")
} // full's listener runs once, with "Cy Moe"
```

A batch is not a transaction. If its body throws, the changes made before are kept and delivered, then the exception
propagates.

## Bindings

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#bind
val source = Property(1)
val target = Property(0)
val link   = target.bind(source) // target follows source; target.set(…) throws BoundPropertyException
source.set(2)                    // target.get == 2
link.close()                     // target keeps 2 and is writable again
```

`bindBidirectional` keeps two properties equal, with conversions where their types differ. The property it is called
on adopts the other's value first.

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#bind-both
val cents = Property(150L)
val text  = Property("")
text.bindBidirectional(cents, (t: String) => t.toLong, (c: Long) => c.toString)
text.get       // "150": the receiver adopts the other side's value first
text.set("99") // cents.get == 99
```

## Collections

`ListProperty`, `SetProperty` and `MapProperty` are not Scala collections: they have their own methods, and each
reports precisely what it changed.

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#list
val lines = ListProperty("a", "b", "c")
lines.onChange(change => steps ++= change.steps)
lines.add("d")    // Inserted(3, [d])
lines(1) = "B"    // Replaced(1, [b], [B])
lines.removeAt(0) // Removed(0, [a])
lines.move(0, 2)  // Moved(0, 2)
```

The steps of a change turn the list as the listener saw it last into the list as it is now; a mirror that applies them
in order ends up equal to the list. `netRemoved` and `netInserted` give the elements that really left or arrived: an
element that was only moved is in neither, which is what removing orphans needs.

`setAll` replaces the content and reports few steps: the elements that match at the start and the end are not touched,
and the middle is a small diff.

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#set-all
val ids = ListProperty(1, 2, 3, 4)
ids.onChange(change => diff ++= change.steps)
ids.setAll(Seq(1, 3, 4, 5)) // Removed(1, [2]), Inserted(3, [5]): the elements that stay are not touched
```

Sets and maps iterate in insertion order on every platform:

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#set-map
val tags   = SetProperty("new")
val scores = MapProperty("math" -> 90)
tags.add("new")     // already there: no change
scores("math") = 95 // Replaced(math, 90, 95)
scores("art") = 70  // Added(art, 70)
scores.asMap        // a live, read-only scala.collection.Map
```

`asSeq`, `asSet` and `asMap` are live read-only views for code that wants Scala's collection API; `snapshot` is an
immutable copy.

## The model seen by frameworks

The resolution engine turns the members Reflection describes into *logical properties*: a member declared
`Property[String]` is a writable `String`, one declared `ReadOnlyProperty[Int]` a read-only `Int`, a `ListProperty` a
list, anything else a plain member. It is what the JSON mapper, Validation, the ORM and UI's forms are built on.

```scala src=guides/property/src/test/scala/guides/property/ResolutionSuite.scala#imports
import com.anjunar.scalaee.property.path.*
import com.anjunar.scalaee.property.resolution.*
```

```scala src=guides/property/src/test/scala/guides/property/ResolutionSuite.scala#resolve
val resolver = PropertyResolver() // shared between threads; it caches the models
val model    = resolver.resolve[Customer]
model.property("name") match
  case Some(name: LogicalProperty.Scalar[Customer]) if name.isWritable => name.set(customer, "Ann")
  case _                                                               => ()
```

A *path* names a property inside a model with a lambda that is never called. The compiler checks it, and two paths
written in different places are equal when they name the same property:

```scala src=guides/property/src/test/scala/guides/property/ResolutionSuite.scala#path
val city = PropertyPath[Customer](_.addresses.each.city) // a PropertyPath[Customer, String]
city.render                                              // "Customer.addresses[*].city"
city == PropertyPath[Customer](_.addresses.each.city)    // true: the same path, written elsewhere
resolver.resolve(city).valueType.show                    // "String"
```

`each` walks into a list or a set, `eachKey` and `eachValue` into a map, and `.get` on a property or an `Option` names
its value; it reads nothing. The policy's rules, Validation's messages and the ORM's queries name properties this way.

## Recipes

### Let a component ignore its own write

A component that writes a value it also observes needs its own listener not to see that write. A flag around the
write does not work inside a batch or a listener, because the listener runs after the flag is cleared. Write inside a
batch and skip what is pending for that one listener:

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#skip-pending
val errors = ListProperty[String]()
val sub    = errors.onChange(_ => external += 1) // counts the writes others make

def render(messages: Seq[String]): Unit =
  Property.batch {
    errors.setAll(messages)
    sub.skipPending() // this listener never sees the component's own write
  }
```

Every other listener of `errors` still sees the write.

### Load a collection when it is first used

A persistence layer can leave a collection empty and have its first access load it. `unload(loader)` marks an empty
collection as not loaded; its next read or write calls the loader, which fills it:

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#unload
val lines = ListProperty[String]()
lines.unload(() => lines.fill(linesOf(7L)))
lines.isLoaded // false: isLoaded, toString and adding a listener do not load
lines.size     // calls the loader once, then answers 2
```

To its listeners a collection that is not loaded is empty, and the load arrives as an insertion. This is how the ORM
loads the collections of an entity, so application code rarely calls it.

### Keep a child's pointer to its owner

`containment(hook)` on a list, a set or a property tells the hook, inside each operation, which elements left and
which entered:

```scala src=guides/property/src/main/scala/guides/property/Model.scala#containment
final class Line(val product: String):
  val order = Property(Option.empty[Order]) // the pointer to the owner, kept by the hook

final class Order:
  self =>
  val lines = ListProperty[Line]()
  lines.containment(new Containment[Line]:
    def left(line: Line): Unit    = if line.order.get.contains(self) then line.order.set(None)
    def entered(line: Line): Unit = line.order.set(Some(self))
  )
```

```scala src=guides/property/src/test/scala/guides/property/PropertySuite.scala#containment-use
val order = new Order
val line  = new Line("tea")
order.lines.add(line)        // line.order is Some(order) when add returns
Property.batch {
  order.lines.remove(line)   // line.order is None at once; listeners run when the batch ends
}
```

The hook runs after the operation stored its elements and before any listener. The ORM's `@Owner` back-pointers are
built on it.

### Use properties in JavaFX

`scala-ee-property-javafx` gives a JavaFX control a property as an `ObservableValue`, a JavaFX `Property` or an
`ObservableList`. Import JavaFX before `com.anjunar.scalaee.property.*`: the bridge's package is called `javafx` and
would hide JavaFX's own.

## Threads and platforms

A property and everything connected to it (listeners, derived values, bindings) belong to one thread at a time; the
core has no locks. Hand a graph to another thread between operations, never during one.

On Node.js with WebAssembly, a call can suspend and let other work run on the one thread before it returns. Await or
load first, then write in one synchronous step; never suspend inside a batch, a listener or `computed`.

The same code runs on the JVM, in a native image and on Scala.js.

## What differs from Jakarta EE

- **First-class observable values, not stringly-typed events.** JavaBeans fire `PropertyChangeEvent`s keyed by field
  name strings; here you subscribe directly to the typed property itself, and collection holders emit structured change
  steps.
- **Queued delivery prevents re-entrant glitches.** A write triggered inside a listener is queued until the current
  listener returns, so downstream subscribers never observe half-applied state.
- **Explicit deterministic lifetimes.** There are no weak listeners relying on GC timing — subscriptions close cleanly
  through their owning `Subscriptions` scope or UI component.
- **One resolution contract across every library.** JSON Binding, Bean Validation, and JPA each inspect Java fields and
  accessors under divergent rules; Scala EE routes all of them through one logical property model.

<!-- pages: written by docsSync -->

---

[← Reflection](../reflection/index.md) · [Contents](../../SUMMARY.md) · [The Property Policy →](policy.md)
