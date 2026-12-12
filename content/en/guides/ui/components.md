# Components

A component is a class that builds its part of the page once, owns what it started, and is gone with everything below
it. This page shows how to write components of your own, with parameters, slots and a lifetime.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Components.scala#imports
import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.ui.component.{AbstractComponent, AbstractCustomComponent, UiThread}
import com.anjunar.scalaee.ui.context.Context
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render, renderInto}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.{Div, ElementComponent}
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.statement.{foreach, when}
import com.anjunar.scalaee.ui.text.TextValue
```

</details>

## Three ways to write a part of a page

| Form | Use it for |
|---|---|
| `final class X extends ElementComponent` with a `tagName` | a component with an element of its own |
| `final class X extends AbstractCustomComponent` | a component whose children stand where it is placed, without an element around them |
| `def x(…)(using AbstractComponent): Unit` | a part that needs neither state nor a lifetime of its own |

A function adds to the component that calls it:

```scala src=guides/ui/src/main/scala/guides/ui/demo/Components.scala#function
/** A part of a page can be a function; it adds to the component that calls it. */
def hint(message: String)(using AbstractComponent): Unit =
  paragraph {
    classes = "demo-result"
    text(message) {}
  }
```

A class is placed with `child(new X(…)) { … }`. Its `compose()` runs once, when the component is mounted; after that the
page changes through holders and [statements](statements.md), not by composing again. There is no virtual copy of the page
and no comparison of old and new: a change goes straight to the node it concerns.

## A component with slots

The DSL's own factories, such as `vbox { … }`, are ordinary functions, and a component of yours can offer the same. The
card below has a title, a body and a row for actions:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/components#a-component-with-slots "component: ui/card")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Components.scala#card-use
final class CardDemo extends ElementComponent:
  val tagName = "div"

  import Card.{card, cardActions, cardTitle, cardTitle_=}

  override def compose(): Unit =
    render(this) {
      val likes = Property(0)
      card {
        cardTitle = likes.map(n => s"A card with $n likes")
        paragraph { text("The body is whatever the block builds.") {} }
        cardActions {
          button("Like") { onClick(_ => likes.modify(_ + 1)) }
        }
      }
    }
```

```scala src=guides/ui/src/main/scala/guides/ui/demo/Components.scala#card
/** A framed box with a title, a body and a row of actions. */
final class Card extends ElementComponent:
  val tagName = "section"

  val titleProperty = Property("")
  private var body: Div    = scala.compiletime.uninitialized
  private var actions: Div = scala.compiletime.uninitialized

  override def compose(): Unit =
    render(this) {
      addClass("demo-card")
      heading(4) { text(titleProperty) {} }
      body = div {}                                        // two places the caller fills
      actions = div { classes = "demo-actions" }
    }

object Card:
  /** The factory: adds a card to the component whose block calls it; the block fills the card's body. */
  def card(init: Card ?=> AbstractComponent ?=> Unit)(using AbstractComponent): Card =
    val mounted = child(new Card) {}
    renderInto(mounted.body) { init(using mounted) }
    mounted

  /** A setter: takes a text, a message or a holder of either. */
  def cardTitle_=[T](value: T)(using card: Card, text: TextValue[T]): Unit =
    TextValue.applyTo(value)(card.titleProperty.set)(using text, card)
  def cardTitle(using card: Card): String = card.titleProperty.get

  def cardActions(init: AbstractComponent ?=> Unit)(using card: Card): Unit =
    renderInto(card.actions)(init)
```

* `child(new Card) {}` mounts the card below the component whose block calls the factory, and the card's `compose()`
  builds its frame.
* `renderInto(target) { … }` runs a block with another component of yours as the parent. That is all a slot is.
* A setter such as `cardTitle = …` is a pair of a getter and `cardTitle_=` that takes the card from the context. With
  `TextValue` it accepts a string, a holder, a [message](i18n.md) or a holder of messages.
* `Card ?=> AbstractComponent ?=> Unit` gives the block both the card, for its setters, and the place its children go.

## Which component a setter means

A setter applies to the nearest component around it that has it. `classes` and `style` mean the element whose block they
stand in, because every element has them; `disabled` means the nearest button, also from a block nested inside the
button. Scala finds it at compile time, so a `buttonType` outside of any button does not compile.

To reach a component from deeper down, or from a handler, give it a name: `val card = summon[Card]` inside its block, or
the value its factory answers, `val save = button("Save") { … }`. Then call its members, `save.disabled = true`.

The [JavaFX](javafx.md) DSL is stricter: a setter that is not in its own component's block is refused with a
`DslScopeException` that names both components.

## Lifetime

| When | What runs |
|---|---|
| mounted | the node is created, or claimed from the server's HTML, then `compose()` builds the children, then `afterCompose()` |
| living | holders and statements change nodes in place |
| removed | children are disposed, last first, then `onDispose()`, then what the component owns, last in, first out |

[▶ Live example](https://docs.anjunar.com/en/guides/ui/components#lifetime "component: ui/lifetime")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Components.scala#stopwatch
final class Stopwatch(log: String => Unit) extends ElementComponent:
  val tagName = "p"

  override def compose(): Unit =
    val seconds = Property(0)
    log("composed")
    // stops with this component
    UiThread.interval(1.second)(seconds.modify(_ + 1))(using this)
    render(this) {
      classes = "demo-result"
      text(seconds.map(n => s"Running for $n s")) {}
    }

  override protected def onDispose(): Unit = log("disposed")

final class LifetimeDemo extends ElementComponent:
  val tagName = "div"

  private val shown = Property(false)
  private val log   = ListProperty[String]()

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button(shown.map(if _ then "Remove the stopwatch" else "Show a stopwatch")) {
          onClick(_ => shown.modify(!_))
        }
      }
      when(shown) { child(new Stopwatch(log.add)) {} }
      ul { foreach(log)(line => li { text(line) {} }) }
    }
```

Show the stopwatch, wait, and remove it: the timer stops with its component. What a component starts belongs to it in one
of these ways:

* `own(subscription)` for listeners, and `own(Subscription.onClose { … })` for anything else to undo;
* `UiThread.schedule(delay) { … }` and `UiThread.interval(period) { … }` for timers;
* `UiThread.runLater { … }` for work after the current event, dropped when the component is gone;
* [`Calls.call`](server-calls.md) for calls to the server, cancelled with the component.

A component that was removed cannot be shown again. Build a new one, and keep the state that must survive outside of it,
or keep the component mounted and hide it.

## Context

A `Context` hands a value to a whole subtree without a parameter on every component in between:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/components#context "component: ui/context")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Components.scala#context
enum Density:
  case Comfortable, Compact

/** How tight a part of the page is: known to everything below the one that provides it. */
val CurrentDensity = Context.create[Property[Density]]("density")

/** A component without an element of its own: its children stand where it is placed. */
final class Entries(names: Seq[String]) extends AbstractCustomComponent:
  override def compose(): Unit =
    render(this) {
      val density = CurrentDensity.require
      ul {
        classIf("demo-compact", density.map(_ == Density.Compact))
        names.foreach(name => li { text(name) {} })
      }
    }

final class ContextDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      val density = Property(Density.Comfortable)
      CurrentDensity.provide(density)
      div {
        classes = "demo-actions"
        Density.values.foreach(value => button(value.toString) { onClick(_ => density.set(value)) })
      }
      child(new Entries(Seq("Reflection", "Property", "CDI"))) {}
    }
```

| Method | Answers |
|---|---|
| `context.provide(value)` | makes `value` known at this component and below it |
| `context.require` | the value of the nearest component above that provides one; fails, naming the context, if none does |
| `context.inject` | the same as an `Option` |
| `context.local` | only a value provided at this very component |

Provide a holder when the value changes. The router, the viewport, the languages, the CDI container and a server render's
request reach your components through contexts.

## When something fails

An exception in `compose()` removes what was mounted so far and goes to the caller. An exception in a timer, in
`UiThread.runLater` or in the continuation of a future on `environment.executionContext` goes to the root's error handler,
`environment.errors`, and the page stays as it is. In a browser that handler writes to the console; a `UiEnvironment`
built with a `UiErrorHandler` of yours reports it where you want. An exception in an event handler is the browser's, which
reports it as an uncaught error.

<!-- pages: written by docsSync -->

---

[← State](state.md) · [Contents](../../SUMMARY.md) · [Elements →](elements.md)
