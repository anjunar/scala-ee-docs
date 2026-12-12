# UI

Scala EE UI writes a user interface once, in a Scala DSL over Property values, and runs it in the browser, on the
server as HTML that the browser then takes over, and in JavaFX.

## What it is for

It builds an application's pages: components with their state, forms over the same model classes the server uses,
and calls to the server through the JAX-RS contract. One kernel owns the components, their lifetime and their state;
each platform adds its widgets and the way they are mounted.

It is scalajs-ui 2.0 for the browser and the successor of scala-jfx for JavaFX, carried over onto one kernel. In
Jakarta EE the nearest thing is Jakarta Faces, but the model differs: a Faces page lives on the server, while a Scala
EE UI page is rendered on the server once and then runs in the browser.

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
addSbtPlugin("com.anjunar" % "sbt-scala-ee-reflection" % "1.1.0-SNAPSHOT")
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
| `scala-ee-ui-rest`, `scala-ee-ui-cdi` | JVM, Scala.js | calls through the JAX-RS client that a component owns; CDI beans in the tree |
| `scala-ee-ui-javafx`, `-javafx-controls`, `-javafx-richtext`, `-javafx-terminal` | JVM, native image | JavaFX's nodes and controls on the same kernel |
| `scala-ee-ui-testkit`, `-browser-testkit` | JVM, Scala.js | headless trees and nodes without a DOM, for tests |
| `scala-ee-ui-rules` | Scalafix | the rule set that moves scalajs-ui 1.1 code |

## Components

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

* A component is a class whose `compose()` builds its children once. `ElementComponent` has its own element, named by
  `tagName`; `AbstractCustomComponent` has none, and its children go where it is placed.
* `render(this) { … }` opens the component's scope, and a factory such as `vbox { … }` creates a child and opens its
  scope in turn. Inside a block, attribute setters such as `classes = Seq("card")` apply to that child.
* `child(new Greeting) {}` places a component of your own. A page may also be a function with a `(using
  AbstractComponent)` parameter, which adds to whatever component calls it.
* A setter that takes a value also takes a holder, a Property or something derived from one, and keeps the element in
  step with it while the component lives. Writes inside one event handler are batched: listeners see the end state
  once.

## Statements

Control flow is a component too, so what it shows comes and goes with its lifetime:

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

| Statement | Shows |
|---|---|
| `when(active) { … }` | its block while `active` is true |
| `whenElse(active) { … } { … }` | one block or the other |
| `foreach(list) { item => … }` | a block per element of a `ListProperty`, moved and removed as the list changes |
| `foreach(items, key) { item => … }` | a block per key of a `Seq` held by a property; the block gets the element's holder |
| `foreachIndexed`, `foreach(set)`, `foreach(map)` | the same over indexes, sets and maps |
| `dynamic(value) { v => … }` | a block built again whenever `value` changes |

## Lifetime and context

A component is composed once, lives while it is mounted, and is disposed with its parent or its root. Everything it
starts belongs to it: the DSL's bindings, `own(subscription)` for listeners and timers of your own, and calls of the
REST module, which are cancelled with it. `onDispose()` is the last hook.

A `Context` gives a value to a whole subtree without passing it down. The router, the theme, a server render's request
and the CDI container reach a tree this way:

```scala src=guides/ui/src/main/scala/guides/ui/Components.scala#context
/** A value for a whole subtree, without passing it down. */
val CurrentUser = Context.create[String]("currentUser")

final class Shell(user: String) extends ElementComponent:
  val tagName = "main"

  override def compose(): Unit =
    render(this) {
      CurrentUser.provide(user)
      child(new Greeting) {}
    }

final class Greeting extends ElementComponent:
  val tagName = "p"

  override def compose(): Unit =
    render(this) { text(s"Hello, ${CurrentUser.require}") {} }
```

`require` fails where no parent provided the value; `inject` gives an `Option`.

## Forms

A form binds to a model whose class carries `@reflect`. Each field is bound to a property, and the model's
[Validation](../validation/index.md) constraints are checked as the values change:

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

```scala src=guides/ui/src/test/scala/guides/ui/UiSuite.scala#form-test
var signedUp = Option.empty[Account]
val account  = Account()
val root     = new TestRoot()
TestRender.mount(new SignUp(account, a => signedUp = Some(a)), root)
val form = root.element.find("form").head

form.fire("submit")                               // a blank name: not sent
assertEquals(signedUp, None)
assertEquals(root.element.find("p").map(_.textContent), Seq("must not be blank", ""))

account.name.set("Ada")                           // as typing into the field does
form.fire("submit")
assertEquals(signedUp, Some(account))
```

A field shows its messages once its value has changed or `validate()` forced it. `validate()` answers whether the form is
valid now. Violations the server sends back are shown at their fields too: the [JSON mapper's](../json-mapper/index.md)
problems carry the path of each.

## Calling the server

The browser calls the server through the same JAX-RS trait the server implements (see the
[JAX-RS guide](../jax-rs/index.md#calling-it)). The quickstart's page lists the tasks and adds one from a form:

```scala src=quickstart/client/src/main/scala/quickstart/TaskList.scala#component
/** The page: a form over a new task, and the list of the tasks the server keeps. */
final class TaskList(tasks: DeferredCalls[TasksApi]) extends ElementComponent:
  val tagName = "main"

  private val shown = ListProperty[Task]()

  override def compose(): Unit =
    given ExecutionContext = environment.executionContext
    tasks(_.list()).foreach(shown.setAll)

    render(this) {
      heading(1) { text("Tasks") {} }

      val draft = new Task
      form(draft) { mounted ?=>
        val title = input(_.title) { placeholder = "What needs doing?" }
        button("Add") { buttonType("submit") }
        paragraph { text(title.messages.map(_.mkString(" "))) {} }

        on("submit") { _ =>
          if mounted.validate() then
            val task = new Task
            task.title.set(draft.title.get)
            tasks(_.add(task)).foreach { saved =>
              shown.add(saved)
              draft.title.set("")
              mounted.resetInteractionState()
            }
        }
      }

      ul {
        foreach(shown) { task => li { text(task.title) {} } }
      }
    }
```

`scala-ee-ui-rest`'s `Calls.call` ties a call to the component that made it, so it is cancelled when the component goes.

## On the server, then in the browser

```scala src=guides/ui/src/main/scala/guides/ui/Main.scala#boot-imports
import com.anjunar.scalaee.ui.browser.UiBrowser
import com.anjunar.scalaee.ui.ssr.UiServer
import org.scalajs.dom
```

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

```scala src=guides/ui/src/test/scala/guides/ui/UiSuite.scala#server-test
val html = Main.html()
assert(html.contains("Count: 0") && html.contains("<button"), html)
```

The server renders the tree to HTML on Node.js; `renderToStringAsync` waits, up to a deadline, for the futures the tree
starts, a route's data for instance. The browser then builds the same tree and claims the server's nodes instead of
creating new ones: `UiBrowser.boot(document)(page)(renderOnClient())` hydrates, and falls back to a client render
outside development builds. Code that must only run in the browser asks `Rendering.isBrowser`; work that must wait
until the page is live goes into `Rendering.afterHydration { … }`. A route preloads what its page shows, so the
hydrating browser requests nothing again.

## Testing

`scala-ee-ui-browser-testkit` mounts a tree on nodes without a DOM, which record what the components write and fire
the events a test asks for. The suites run on Node.js:

```scala src=guides/ui/src/test/scala/guides/ui/UiSuite.scala#test-imports
import com.anjunar.scalaee.ui.browser.testkit.{TestRender, TestRoot}
```

```scala src=guides/ui/src/test/scala/guides/ui/UiSuite.scala#test
val root = new TestRoot()                         // nodes without a DOM, which record what is written to them
TestRender.mount(new Counter, root)
val increment = root.element.find("button").head
assertEquals(increment.textContent, "Increment")
increment.fireClick()
assert(root.html.contains("Count: 1"), root.html)
```

What needs a real browser, a hydration that claims server nodes or the layout of a page, runs in Playwright.

## Recipes

### Translate the texts

Messages are written in the source language with the `i18n"…"` interpolator, as the examples above do. A catalog,
`MessageCatalog.translations(I18nLocale.De -> Seq(i18n"Increment" -> "Erhöhen"))`, translates them; an
`I18nResolver` over the catalog and an `I18nConfig` with the supported locales make the runtime, which the root gets at
boot (`UiBrowser.environment(i18n)`, `UiServer.environment(i18n)`). A message's text is a holder: when the runtime's
locale changes, every text follows. `{count|one|many}` in a message chooses a plural form.

### Edit rich text

The editor of [scalajs-ember 2.0](ember.md) is a field of a form like an `input`, with Markdown as its value.

### Show the same view model in JavaFX

A view model that uses only Property and the core's statements is shared between the browser and JavaFX unchanged.
The view is per platform: `label` for `text`, `onAction` for `onClick`, `FxRuntime.launch` for `UiBrowser.render`. In
JavaFX the tree runs on the FX thread; work that finishes elsewhere comes back through `environment.executionContext`.

### Move from scalajs-ui 1.1

The Scalafix rule `ScalaEeUi` of `scala-ee-ui-rules` rewrites the packages, the cursors, the mounting and the JSON
mapping of a scalajs-ui 1.1 application, and reports what it cannot decide, with its location. Add
`sbt-scalafix`, put `"com.anjunar" %% "scala-ee-ui-rules"` in `scalafixDependencies`, run `scalafix ScalaEeUi` per
project, and work through the report and the compiler's errors. The repository's
`docs/guide/migrating-from-scalajs-ui.md` lists each rewrite and each report. The editor moved to
[scalajs-ember 2.0](ember.md).

## What differs from Jakarta EE

* **The page runs in the browser.** Jakarta Faces keeps the component tree on the server and posts every event back;
  here the server renders the first HTML, and the browser takes it over and runs the components itself.
* **State is Property.** A component's state is held in Property values, and the DOM follows them; there is no
  expression language, no managed bean scope for a view, and no view state to send back and forth.
* **One model on both sides.** The form's model is the class the JSON mapper sends and the server validates, with the
  same constraints and the same messages.
* **Tests need no browser** for what the tree does: the test kit's nodes record it on Node.js or the JVM.
