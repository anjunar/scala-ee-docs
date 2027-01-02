# UI

Scala EE UI lets you author a user interface once in a type-safe Scala 3 DSL over observable `Property` state — and run
it in the browser, render it as HTML on Node.js for seamless hydration, or mount it as native JavaFX scenes.

[▶ Live example](https://docs.anjunar.com/en/guides/ui "component: ui/counter")

This counter arrived as server-rendered HTML and hydrated into a live Scala EE UI component in your browser (when
reading on GitHub, follow the link above to interact with it). Throughout this section, every live example runs the
exact Scala code displayed beside it.

## What it is for

Scala EE UI powers application screens: reactive components with deterministic lifetimes, forms bound straight to your
shared server models, and component-scoped calls over JAX-RS traits. One small kernel manages component trees, state
subscriptions, and disposal; platform adapters supply DOM, SSR, or JavaFX nodes.

It succeeds both `scalajs-ui 1.1` for the web and `scala-jfx` for desktop JavaFX. Compared with Jakarta Faces, the
execution model flips: instead of holding a stateful component tree on the server and posting every interaction back,
the server renders initial HTML once and the browser hydrates and drives the UI locally.

| Platform | Module | How a tree is mounted |
|---|---|---|
| Browser | `scala-ee-ui-browser` | `UiBrowser.render`, or `UiBrowser.boot` to take over the server's HTML |
| Server (Node.js) | `scala-ee-ui-ssr` | `UiServer.renderToString`, `renderToStringAsync` |
| JavaFX | `scala-ee-ui-javafx` | `FxRuntime.launch`, `FxRuntime.mountRoot` |

## The build

A browser module is a Scala.js project. Forms bind through the model's description, so Reflection's plug-in comes too:

```sbt src=guides/project/plugins.sbt#scalajs-plugin
addSbtPlugin("org.scala-js" % "sbt-scalajs" % "1.23.0")
```

```sbt src=guides/project/plugins.sbt#reflection-plugin
addSbtPlugin("com.anjunar" % "sbt-scala-ee-reflection" % "2.0.0")
```

```sbt src=guides/build.sbt#ui
lazy val ui = project
  .in(file("ui"))
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // the models a typed form binds carry @reflect
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-browser"),                // components, the HTML DSL, the DOM, hydration
      ee("scala-ee-ui-ssr"),                    // the same tree as HTML, on Node.js
      ee("scala-ee-ui-browser-router"),         // addresses and pages
      ee("scala-ee-ui-browser-viewport"),       // windows, notifications, overlays
      ee("scala-ee-ui-browser-controls"),       // tabs, calendar, carousel, table, grid, list
      ee("scala-ee-ui-browser-charts"),         // charts: lines, bars, or both
      ee("scala-ee-ui-browser-forms"),          // forms over a model, checked by Scala EE Validation
      ee("scala-ee-ui-browser-webauthn"),       // passkeys
      ee("scala-ee-ui-rest"),                   // calls that belong to a component
      ee("scala-ee-ui-browser-testkit") % Test, // nodes without a DOM, for tests on Node.js
      ee("scala-ee-ui-testkit") % Test,         // a clock the test moves
      munit
    )
  )
```

| Artifact | Platforms | What it adds |
|---|---|---|
| `scala-ee-ui-core` | JVM, Scala.js | the kernel: components, their tree and lifetime, the DSL's base, statements, context, i18n |
| `scala-ee-ui-browser` | Scala.js | HTML components and events, the DOM, hydration |
| `scala-ee-ui-ssr` | Scala.js | the browser's tree rendered to HTML on Node.js |
| `scala-ee-ui-forms`, `-browser-forms` | JVM, Scala.js | forms over a model, with live validation |
| `scala-ee-ui-browser-router`, `-viewport`, `-controls`, `-webauthn` | Scala.js | routes, windows and notifications, tables, grids, lists, calendar, combo box, WebAuthn |
| `scala-ee-ui-charts`, `-browser-charts` | JVM, Scala.js | axes, lines and bars as numbers; charts of them in a page |
| `scala-ee-ui-rest`, `scala-ee-ui-cdi` | JVM, Scala.js | calls through the JAX-RS client that a component owns; CDI beans in the tree |
| `scala-ee-ui-javafx`, `-javafx-controls`, `-javafx-richtext`, `-javafx-terminal` | JVM, native image | JavaFX's nodes and controls on the same kernel |
| `scala-ee-ui-testkit`, `-browser-testkit` | JVM, Scala.js | headless trees and nodes without a DOM, for tests |
| `scala-ee-ui-rules` | Scalafix | the rule set that moves scalajs-ui 1.1 code |

## A component

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/Components.scala#imports
import com.anjunar.scalaee.property.{ListProperty, Property, computed}
import com.anjunar.scalaee.ui.context.Context
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.html.VBox.vbox
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.statement.{foreach, when}
```

</details>

```scala src=guides/ui/src/main/scala/guides/ui/Components.scala#counter
final class Counter extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      val count = Property(0)
      vbox {
        text(count.map(n => s"Count: $n")) {}       // follows the property while the component lives
        button(i18n"Increment") { onClick(_ => count.set(count.get + 1)) }
      }
    }
```

A component is a class whose `compose()` builds its children once. It does not run again when something changes. `count` is a
[Property](state.md), the text follows it, and only the text is written anew. Everything a component starts belongs to it and ends with it.

Control flow is made of components too, so what it shows comes and goes with its lifetime:

```scala src=guides/ui/src/main/scala/guides/ui/Components.scala#statements
final class Shopping(items: ListProperty[String]) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      heading(2) { text(i18n"Shopping list") {} }
      when(computed(items().isEmpty)) {                  // shown while the list is empty
        paragraph { text(i18n"Nothing to buy.") {} }
      }
      ul {
        foreach(items) { item => li { text(item) {} } } // one item per element, moved and removed with the list
      }
    }
```

| Page | What you learn there |
|---|---|
| [State](state.md) | holders, what is computed from them, batches |
| [Components](components.md) | parameters, slots, lifetime, a context for a whole subtree |
| [Elements](elements.md), [Events](events.md) | HTML in the DSL, keys, the mouse, buttons |
| [Layout](layout.md), [Images](images.md) | boxes, drawers, pictures that load in time |
| [Statements](statements.md) | `when`, `foreach`, `dynamic` |
| [Styles](styling.md) | the four designs and your own classes |

## Mounting it

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/Main.scala#boot-imports
import com.anjunar.scalaee.ui.browser.UiBrowser
import com.anjunar.scalaee.ui.ssr.UiServer
import org.scalajs.dom
```

</details>

```scala src=guides/ui/src/main/scala/guides/ui/Main.scala#browser
/** In the browser: build the tree and mount it. */
def mount(): Unit =
  UiBrowser.render(dom.document.getElementById("root"))(new Counter)
```

```scala src=guides/ui/src/main/scala/guides/ui/Main.scala#server
/** On Node.js: the same tree as HTML, for the browser to hydrate. */
def html(): String =
  UiServer.renderToString()(new Counter)
```

An application has more than one page, speaks more than one language and opens windows:

| Page | What you learn there |
|---|---|
| [Router](router.md) | addresses, parameters, data before the page, errors |
| [Languages](i18n.md) | translations, plurals, a change of language in the open page |
| [Rendering on the server](rendering.md) | HTML first, then the same page alive |
| [Windows and notifications](windows.md) | dialogs, messages, menus above the page |
| [Testing](testing.md) | components without a browser, in milliseconds |

## Forms

A form binds to a model whose class carries `@reflect`. Each field is bound to a property, and the model's
[Validation](../validation/index.md) constraints are checked as the values change:

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/SignUp.scala#form-imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
```

</details>

```scala src=guides/ui/src/main/scala/guides/ui/SignUp.scala#form
@reflect final class Account:
  @NotBlank val name = Property("")
  @Email val email   = Property("")

final class SignUp(account: Account, done: Account => Unit) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      form(account) { mounted ?=>
        val name  = input(_.name) {}                             // bound to the property, checked as it changes
        val email = input(_.email) {}
        paragraph { text(name.messages.map(_.mkString(" "))) {} } // the property's messages
        paragraph { text(email.messages.map(_.mkString(" "))) {} }
        button("Sign up") { buttonType("submit") }
        on("submit") { _ => if mounted.validate() then done(account) }
      }
    }
```

The model is the class the server has as well, so a rule is written once. A violation that only the server can find appears at its field too.

| Page | What you learn there |
|---|---|
| [Forms](forms.md) | fields, groups, lists, messages, the server's answer |
| [Combo box](combo-box.md), [Calendar](calendar.md), [Image cropper](image-cropper.md) | fields that are more than a line of text |
| [Rich text](ember.md) | the editor, a field like the others, and the engine below it |

## Lists, tables, charts and tabs

| Page | What you learn there |
|---|---|
| [Data from the server](remote-data.md) | a list that loads what somebody looks at |
| [Table](table.md), [Editing in a table](table-editing.md) | ten thousand rows, sorted, selected, changed in place |
| [Data grid](data-grid.md), [Virtual list](virtual-list.md) | cards, and entries of different heights |
| [Charts](charts.md) | rows as bars, as lines, or as both |
| [Tabs](tabs.md), [Carousel](carousel.md) | one of several things |

## The application around it

The browser calls the server through the JAX-RS trait the server implements. There is no second description of it, and a call ends with the
component that made it.

| Page | What you learn there |
|---|---|
| [Calling the server](server-calls.md) | calls, what is shown meanwhile, what happens if they fail |
| [Scala EE Remote](remote.md) | pages that live on the server and are only shown by the browser |
| [CDI in the tree](cdi.md) | beans in a component |
| [Passkeys](webauthn.md) | signing in without a password |
| [JavaFX](javafx.md) | the same kernel, a desktop application |

The [quickstart](../../start/quickstart.md) puts a server and a page together in about fifteen minutes, and the [tutorial](../../tutorial/index.md) writes a
whole blog.

## Move from scalajs-ui 1.1

The components and the DSL are the same, the packages and the state are new, and a Scalafix rule changes most of it.
[Moving from scalajs-ui 1.1](moving.md) has the steps. The editor moved to [Ember](ember.md#coming-from-1x).

## What differs from Jakarta EE

* **The page runs in the browser.** Jakarta Faces keeps the component tree on the server and posts every event back; here the server renders
  the first HTML, and the browser takes it over and runs the components itself. An application can choose the other way for
  its pages, over a WebSocket and with the same components: [Scala EE Remote](remote.md).
* **State is Property.** A component's state is held in Property values, and the DOM follows them; there is no expression language, no
  managed bean scope for a view, and no view state to send back and forth.
* **One model on both sides.** The form's model is the class the JSON mapper sends and the server validates, with the same constraints and
  the same messages.
* **Tests need no browser** for what the tree does: the test kit's nodes record it on Node.js or the JVM.

<!-- pages: written by docsSync -->

---

[← Transaction](../transaction/index.md) · [Contents](../../SUMMARY.md) · [State →](state.md)
