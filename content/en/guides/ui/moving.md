# Moving from scalajs-ui 1.1

Scala EE UI's browser modules are scalajs-ui, carried over onto a kernel of their own. The components, the DSL, the controls, the
router, the styles and the HTML that the server sends are the same. What changed is mostly names, and a Scalafix rule changes
those.

## What stays and what changes

| Stays | Changes |
|---|---|
| the DSL: `render(this) { div { … } }`, settings, events | the packages: `com.anjunar.scalaee.ui` |
| the controls and their settings | state is Scala EE Property: `ui.core.state` is `com.anjunar.scalaee.property` |
| the router's routes, links and errors | the cursor is gone: `compose()` has no parameter |
| the class names and the stylesheets | checks of a form are constraints of Scala EE Validation |
| a page's HTML, so a page still hydrates | the JSON mapper is the one of the server |
| | the editor lives in [scalajs-ember 2.0](ember.md) |

## Before

1. Bring the project to Scala 3.9.0, sbt 2.1.2 and Scala.js 1.23.0.
2. Put the new modules in place of the old ones. They are named alike: `scalajs-ui-router` is `scala-ee-ui-browser-router`.
   [The overview](index.md#the-build) lists them.
3. Enable [Reflection's plug-in](../reflection/index.md) in each project with a form or a JSON model. The models get `@reflect`,
   which is how a form finds their members.
4. Commit, so that you can read afterwards what the rule did.

## The rule

| Where | What |
|---|---|
| `project/plugins.sbt` | `addSbtPlugin("ch.epfl.scala" % "sbt-scalafix" % "0.14.9")` |
| `build.sbt` | `ThisBuild / scalafixDependencies += "com.anjunar" %% "scala-ee-ui-rules" % "1.1.0"` |
| run, for each project | `sbt "scalafix ScalaEeUi"` |

The rule reads the sources and does not compile them. It therefore works on code that does not compile at the moment, and a second
time on code that is half moved. What it cannot decide, it reports with the line. After a `git checkout` of older sources add
`--no-cache`, or sbt-scalafix skips files that it has seen before.

These are the changes you will see most:

| 1.1 | Now |
|---|---|
| `import ui.core.state.*` | `import com.anjunar.scalaee.property.*` |
| `compose(cursor: Cursor)`, `render(this, cursor)` | `compose()`, `render(this)` |
| `(using AbstractComponent, Cursor)` | `(using AbstractComponent)` |
| `cursor.isBrowser`, `cursor.afterHydration(() => body)` | `Rendering.isBrowser`, `Rendering.afterHydration { body }` |
| `addDisposable(() => body)` | `own(Subscription.onClose { body })` |
| `observeWithoutInitial(f)` | `onChange((_, value) => f(value))` |
| `subscribeBidirectional(a, b)` | `b.bindBidirectional(a)` |
| `input("name")` in a form with a model | `input(_.name)` |
| `form.validate().isEmpty` | `form.validate()`, which answers whether the form is valid |
| `Runtime.mount(page, DomCursor.root(element))` | `UiBrowser.render(element)(page)` |
| `import ui.editor.*` | `import ember.editor.control.*` |

## By hand

The compiler names the rest. The usual ones:

**An element is needed.** `addClass`, `setAttribute` and `host` belong to an `ElementComponent` now, and no longer to every
component. Give the parameter that type.

**Lists have names for what they do.** A `ListProperty` was a Scala buffer. `+=` is `add`, `remove(index)` is `removeAt(index)`,
and `remove(value)` removes a value. To use the collection's methods, take the values first: `items.snapshot.map(…)`.

**Cleaning up.** A component's `dispose()` is final. Move its content to `onDispose()`, which runs after the children are gone,
or better to `own(…)` at the place that started what has to stop. On a subscription, `dispose()` is `close()`.

**Equal values.** `setAlways` told everybody about a value that had not changed. Property does not: put what changed into the
value, or create the holder with `Equality.never`.

**Mounting.** `UiBrowser.boot`, `UiBrowser.render` and `UiServer.renderToStringAsync` are in place of `Runtime` and the three
cursors. [Rendering on the server](rendering.md) shows both ends.

**Languages.** The runtime of a tree belongs to its root. Give it to `UiBrowser.environment(i18n)`, and not to a component.

**Controls of your own.** A control has a `value`, a list `checks`, and a list `messages`. Observers that called `validate()`
go: messages follow the value.

**JSON.** The old mapper sent what had changed. The new one writes the whole document, which is what a server that merges needs.
To send less, write with a [view](../json-mapper/index.md#writing-with-a-view).

**Calls.** Pages that used `HttpJson` declare a contract instead and [call it](server-calls.md), and a call then ends with its
component.

## Test as you go

Move one project at a time, from the shared ones to the application. `scala-ee-ui-browser-testkit` runs a
[component's tests](testing.md) on Node.js without a browser. In a page that the server renders, look for hydration faults
first: a development build reports the first element that does not fit.

The [full list](https://github.com/anjunar/scala-ee-ui/blob/master/docs/guide/migrating-from-scalajs-ui.md) of what the rule
rewrites and reports is in the repository. The documentation site of the old version, 65 files, was moved this way.

## From scala-jfx

The [JavaFX](javafx.md) modules are scala-jfx on the same kernel.

1. Replace the artifacts by `scala-ee-ui-javafx-controls`, and the package `com.anjunar.scala.jfx` by
   `com.anjunar.scalaee.ui.javafx`. Components, context, statements and the DSL's base are the core's, below
   `com.anjunar.scalaee.ui`.
2. `addSubscription` is `own`, and `ownFx` for a subscription of JavaFX.
3. The scheduler and the error handler are the root's: `FxRuntime.launch(…, environment = FxEnvironment(i18n, errors))`. A
   component reads them as `environment.dispatcher` and `environment.errors`.
4. Afterwards, if you like, make state Property's in place of JavaFX's. Each setting takes both, so it can go line by line.

<!-- pages: written by docsSync -->

---

[← JavaFX](javafx.md) · [Contents](../../SUMMARY.md) · [Rich text with scalajs-ember 2.0 →](ember.md)
