# Rich text with Ember 3.7

Ember (`scala-ee-ui-ember`) is a structured rich-text editor built on an immutable document engine — ready to drop into any Scala
EE UI form as a Markdown field, or composed headlessly on Node.js for server-side document processing.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember "component: ember/overview")

Edit directly inside the live surface above: format headings, insert lists or tables, undo changes, or paste external
content. The tabs below inspect the exact same immutable document live as Markdown, JSON, HTML, and its internal node
tree.

<details><summary>Imports</summary>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Playground.scala#imports
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, ariaPressed, ariaPressed_=, role, role_=, tabIndex, tabIndex_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{addClass, classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import ember.editor.toolbar.ToolbarGroup
```

</details>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Playground.scala#playground
/** An editor and below it the document it edits, written anew after every commit. */
final class Playground(
    bench: Workbench,
    first: Source = Source.Markdown,
    tools: Tools => Vector[ToolbarGroup] = _.all
) extends ElementComponent:
  val tagName = "div"

  def this(markdown: String, first: Source, tools: Tools => Vector[ToolbarGroup]) =
    this(Workbench(markdown), first, tools)

  private val shown  = Property(first)
  private val source = Property("")
  private val count  = Property("")
  private val note   = Property("")

  override def compose(): Unit =
    addClass("demo-editor")
    render(this) {
      child(Surface(bench, "Example document", tools, note.set)) {}
      div {
        classes = "demo-editor__tabs"
        for tab <- Source.values do
          button(tab.label) {
            buttonType("button")
            ariaPressed = shown.map(_ == tab)
            classIf("is-active", shown.map(_ == tab))
            onClick(_ => shown.set(tab))
          }
        span { classes = "demo-editor__count"; text(count) {} }
      }
      div {
        classes = "demo-editor__source"
        tabIndex = 0
        ariaLabel = "The document"
        text(source) {}
      }
      div { classes = "demo-error"; role = "status"; text(note) {} }
    }

    def refresh(): Unit =
      source.set(shown.get.of(bench))
      count.set(s"${bench.words} words · ${bench.session.document.size} nodes")

    refresh()
    own(shown.onChange((_, _) => refresh()))
    val commits = bench.session.onCommit { commit =>
      if commit.documentChanged then  // a moved caret changes nothing here
        note.set("")
        refresh()
    }
    own(Subscription.onClose(commits.dispose()))

  override protected def onDispose(): Unit = bench.session.dispose()
```

## Two ways to use it

**The control.** `editor("body")` is a field of a form, its value is Markdown, and a few plug-ins say what the toolbar offers. That is all most
applications need: [The control](ember/control.md), [In a form](ember/form-field.md).

```scala src=guides/ember/src/main/scala/guides/ember/ArticleForm.scala#form
@reflect final class Article:
  val title = Property("")
  val body  = Property("") // Markdown

final class ArticleForm(article: Article) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      form(article) {
        input(_.title) {}
        // a field of the form like any other, bound to article.body by its name
        editor("body") {
          // paragraphs, marks, undo; the plug-ins decide what the toolbar offers
          basePlugin()
          headingPlugin()
          listPlugin()
          linkPlugin()
        }
      }
    }
```

**The engine.** Whoever needs a node of their own, another toolbar or another format puts the parts together. The examples of this section are
made that way, and their code is on the pages.

## The build

```sbt src=guides/build.sbt#ember
lazy val ember = project
  .in(file("ember"))
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      "com.anjunar" %% "scala-ee-ui-ember-control" % "3.7.0", // the editor as a form control, with every module
      munit
    ),
    // the Markdown codec's regular expressions need ES2018
    scalaJSLinkerConfig ~= (_.withESFeatures(_.withESVersion(org.scalajs.linker.interface.ESVersion.ES2018)))
  )
```

`scala-ee-ui-ember-control` brings all the modules of this guide. A program that only works on texts, on a server for instance, takes the headless ones.

| Module | What it holds |
|---|---|
| `scala-ee-ui-ember-core` | [the document](ember/document.md), [the session](ember/session.md), [extensions](ember/extensions.md) |
| `-rich-text` | [paragraphs, headings, quotes, marks](ember/rich-text.md) |
| `-list`, `-link`, `-code`, `-image`, `-table` | [lists](ember/lists.md), [links](ember/links.md), [code](ember/code.md), [images](ember/images.md), [tables](ember/tables.md) |
| `-history` | [undo and redo](ember/history.md) |
| `-markdown`, `-json`, `-html` | the formats: [Markdown](ember/markdown.md), [JSON](ember/json.md), [HTML](ember/html.md) |
| `-standard` | the rules that connect node types and formats |
| `-ui` | [the view](ember/rendering.md) on Scala EE UI |
| `-browser`, `-browser-support` | [selection](ember/selection.md), [input, keys](ember/input.md), hydration |
| `-clipboard` | [copy, cut, paste, drop](ember/clipboard.md) |
| `-toolbar` | [a toolbar](ember/input.md#a-toolbar) and dialogs |
| `-code-highlighting` | [colours for code](ember/code.md#colours) |
| `-forms` | the editor's text as the value of a field, uploads |
| `-control` | [the control](ember/control.md) |

Everything up to `-standard` is headless and runs in a plain Node.js process.

## Four ideas

* **The document is a value.** It is immutable and always valid. Whoever has one has nothing to check.
* **Every change is a transaction.** It succeeds as a whole or leaves nothing behind, whoever wanted it: a key, a paste, a button, a call
  from outside.
* **The browser does not edit.** It says what the user wants. A command changes the document, and the view shows the document. There is no
  `execCommand` and no HTML that has to be cleaned afterwards.
* **There is one door.** Addresses, attributes and types of node come into a document through the same checks, from the keyboard, the clipboard,
  Markdown and JSON alike.

## The order of the pages

[The control](ember/control.md) and [In a form](ember/form-field.md) are enough for an application that edits texts. The next three pages explain
how it works: [document](ember/document.md), [session](ember/session.md), [extensions](ember/extensions.md). Then there is a page for each kind of
content, three for what people do with it, and [Nodes of your own](ember/custom-nodes.md), which builds one from the beginning to the end.

## Coming from 2.0

* **The artifacts** are called `scala-ee-ui-ember-…`, where they were `scalajs-ember-…`. The packages are the same.
* **The input types**, as `EditorMode`, `InputIntent` and `TabPolicy`, moved from `ember.editor.browser` to `ember.editor.input`.
* **The node types** have more fields. A pattern that takes a node apart by position needs a wildcard for each.

The repository has a guide for every release, the first is
[Migration to 3.0](https://github.com/anjunar/scala-ee-ui-ember/blob/master/docs/MIGRATION-3.0.md).

## Coming from 1.x

The engine is the same. New is the layer below the view.

* **The view** is mounted on a root instead of a cursor: `DocumentView.mount(session, new DomRoot(element), views)`. `renderToHtml` renders with Scala
  EE UI's server environment.
* **The control** comes from `ember.editor.control` instead of `ui.editor` of `scalajs-ui-editor`; its elements are the same. The Scalafix rule
  `ScalaEeUi` changes the imports together with the rest of a scalajs-ui 1.1 application ([Moving from scalajs-ui 1.1](moving.md)).
* **The build** has Scala 3.9 and Scala.js 1.23. An application with forms also enables the plug-in of
  [Scala EE Reflection](../reflection/index.md).

## Limits

* The view of this guide runs in a browser and in the server rendering of Scala EE UI on Node.js. The headless modules run on the JVM as well.
* The Markdown parser needs ES2018 for its regular expressions, as the build above sets it.
* There is no editing by several people at once.
* Some messages of the engine are in German, the reason why an address was refused for instance. The control has its own words in
  [`EditorMessages`](ember/control.md#words-in-the-interface).

<!-- pages: written by docsSync -->

---

[← Moving from scalajs-ui 1.1](moving.md) · [Contents](../../SUMMARY.md) · [The editor control →](ember/control.md)
