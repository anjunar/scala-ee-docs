# Rich text with scalajs-ember 2.0

scalajs-ember is a rich-text editor engine for Scala.js. One immutable document drives the HTML the server sends and
the editor in the browser; there is no `contenteditable` command layer underneath. Version 2.0 renders through Scala EE
UI and brings the editor as a form control.

## What it is for

Wherever a page edits formatted text, an article, a comment or a description, the editor is a field of a
[Scala EE UI form](index.md#forms), and its value is Markdown. Underneath it is an engine of its own: documents,
transactions, commands, formats and a view, which an application can use without the control.

2.0 changes the view layer, not the engine. scalajs-ember 1.x rendered through scalajs-ui 1.1; 2.0 renders through
Scala EE UI 1.x. scalajs-ui 1.1.7's editor, `scalajs-ui-editor` in the package `ui.editor`, moved into it as
`scalajs-ember-control`, package `ember.editor.control`, with the same DSL. Jakarta EE has nothing of this kind.

## The build

```sbt src=guides/build.sbt#ember
lazy val ember = project
  .in(file("ember"))
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      "com.anjunar" %% "scalajs-ember-control" % "2.0.0-SNAPSHOT", // the editor as a form control, with every module
      munit
    ),
    // the Markdown codec's regular expressions need ES2018
    scalaJSLinkerConfig ~= (_.withESFeatures(_.withESVersion(org.scalajs.linker.interface.ESVersion.ES2018)))
  )
```

`scalajs-ember-control` brings every module it needs. A program that only works on documents, on a server say,
depends on the headless modules alone: `scalajs-ember-core`, `-rich-text` and the formats it reads and writes,
`-markdown`, `-json` or `-html`.

| Module | What it holds |
|---|---|
| `scalajs-ember-core` | the immutable document, transactions, commands, extensions |
| `scalajs-ember-rich-text`, `-list`, `-link`, `-image`, `-code`, `-table` | the node types and their commands |
| `scalajs-ember-history` | undo and redo with explicit grouping |
| `scalajs-ember-markdown`, `-json`, `-html` | CommonMark, a versioned JSON wire format, the semantic HTML |
| `scalajs-ember-ui`, `-browser`, `-browser-support` | the view on Scala EE UI, hydration, selection and input in the browser |
| `scalajs-ember-clipboard`, `-toolbar`, `-code-highlighting` | copy and paste, an accessible toolbar, syntax highlighting |
| `scalajs-ember-standard`, `-forms`, `-control` | the standard node set, the editor as a field, the form control |

The core, rich text, history and the three formats are headless: no DOM and no UI runtime. They run in a plain Node.js
process.

## The editor in a form

```scala src=guides/ember/src/main/scala/guides/ember/ArticleForm.scala#form-imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.html.ElementComponent
import ember.editor.control.Editor.*
import ember.editor.control.plugins.{basePlugin, headingPlugin, linkPlugin, listPlugin}
```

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
        editor("body") {   // a field of the form like any other, bound to article.body by its name
          basePlugin()     // paragraphs, marks, undo; the plug-ins decide what the toolbar offers
          headingPlugin()
          listPlugin()
          linkPlugin()
        }
      }
    }
```

```scala src=guides/ember/src/test/scala/guides/ember/EmberSuite.scala#form-use
val article = Article()
article.body.set("## Notes\n\nFirst *draft*.\n")
val root = new SsrRoot()                             // rendered as the server renders it
Runtime.mountRoot(new ArticleForm(article), root, UiServer.environment())
val html = root.collectHtml()
assert(html.contains("<textarea") && html.contains("First *draft*."), html) // works without JavaScript too
```

* The editor is a `FieldControl[String]` of Scala EE UI's forms. Inside `form(model)` it binds to the model's property
  of its name; `editor("body", standalone = true)` is a field of its own, whose `valueProperty` an application reads.
* Markdown is its value everywhere. On the server an editable editor renders a `textarea` with the Markdown, so the
  form works without JavaScript, and a read-only one renders the Markdown's HTML. In the browser both become the
  editor's surface once the page is live.
* The plug-ins decide which node types and toolbar commands the editor offers: `basePlugin`, `headingPlugin`,
  `listPlugin`, `linkPlugin`, `imagePlugin`, `codePlugin`, `tablePlugin` and `horizontalRulePlugin`.
* `mediaUrlPolicy` says which image addresses are allowed, `mediaUploader` where a pasted or dropped image goes.
* The Markdown codec uses regular expressions that Scala.js supports from ES2018 on, so a page with the editor links
  with ES2018 or later, as the build above does.

## Documents, sessions and commands

The engine can be used without the control. A session holds a document and applies commands to it, each as one
transaction:

```scala src=guides/ember/src/main/scala/guides/ember/Headless.scala#document-imports
import ember.editor.core.*
import ember.editor.markdown.{LossPolicy, MarkdownCodec}
import ember.editor.richtext.*
import ember.editor.standard.{MarkdownSupports, ParagraphSupport}
import ember.editor.ui.DocumentView
```

```scala src=guides/ember/src/main/scala/guides/ember/Headless.scala#session
/** An empty document, a session over it, and three commands: no DOM involved. */
def write(): Document =
  val generator = NodeIdGenerator.sequential()
  val resolved  = ExtensionResolver.resolve(Vector(RichText(generator))).getOrElse(sys.error("extensions"))
  val document  = RichText.emptyDocument(resolved.schema, generator).getOrElse(sys.error("document"))
  val session   = EditorSession.create(document, resolved, resolved.sessionConfig()).getOrElse(sys.error("session"))

  session.update(_.setSelection(RichText.caretAtStart(session.document)))
  session.dispatch(RichText.InsertText, "Hello, ")
  session.dispatch(RichText.ToggleMark, StandardMarks.Strong) // what is typed next is strong
  session.dispatch(RichText.InsertText, "Ember")
  session.document                                            // immutable: each command made a new one
```

```scala src=guides/ember/src/main/scala/guides/ember/Headless.scala#formats
def markdown(document: Document): String =
  MarkdownCodec.encode(document, MarkdownSupports.everything(), LossPolicy.Strict) match
    case Right(encoded) => encoded.source
    case Left(error)    => sys.error(error.render)            // Strict refuses to lose anything

def html(document: Document): String =
  DocumentView.renderToHtml(document, ParagraphSupport.views) // the server's HTML, which the browser claims
```

```scala src=guides/ember/src/test/scala/guides/ember/EmberSuite.scala#formats-use
val document = Headless.write()
assertEquals(Headless.markdown(document), "Hello, **Ember**\n")
assert(Headless.html(document).contains("<strong>Ember</strong>"))
```

Three ideas carry it:

* **The document is immutable and always valid.** A `Document` only comes from `Document.build`, which checks its
  invariants; holding one means nothing more needs checking.
* **Every change is one transaction.** A command turns an intent into a transaction, which yields the new document, a
  change set and a mapping of positions in one step. History and selection follow from them.
* **The view is rendered once and claimed by the browser.** The same description renders the server's HTML and the
  editable surface; hydration claims the page instead of building it again.

`DocumentView.mount(session, new DomRoot(element), views)` mounts the editable view in a browser; `mountChild` does
so under a component of a Scala EE UI tree.

## Formats

* **Markdown**: a CommonMark 0.31.2 parser and writer. It reproduces 651 of the 652 examples of the conformance suite.
  What CommonMark cannot express, underline or an image's size, fails the export under `LossPolicy.Strict` and is
  reported in `EncodedMarkdown.losses` under `AllowLossy`, never dropped silently.
* **JSON**: the document only, versioned, with migrations between versions, and strict for input from outside.
* **HTML**: one semantic description for the editable surface and the page the server delivers.

## Moving from 1.x

* **The UI runtime.** A view is mounted on a render root instead of a cursor, `DocumentView.mount(session, new
  DomRoot(element), views)`, and `renderToHtml` renders on Scala EE UI's server environment.
* **The editor control.** Code that used `scalajs-ui-editor` imports `ember.editor.control` instead; its DSL is the
  same. Scala EE UI's Scalafix rule `ScalaEeUi` moves these imports together with the rest of a scalajs-ui 1.1
  application ([Move from scalajs-ui 1.1](index.md#move-from-scalajs-ui-1-1)).
* **The build.** Scala 3.9 and Scala.js 1.23. A typed form binds through the model's description, so an application
  with forms also enables Scala EE Reflection's plug-in.

## Limits

* Scala.js only. The headless modules run on Node.js; the view needs a browser or Scala EE UI's server render.
* Ember has no renderer, virtual DOM or scheduler of its own: the view is built on Scala EE UI.
* The stored JSON is the document only: no selection, history or revision.
* Tab leaves the editor by default. Indenting on Tab is opt-in (`EditorBindings.tabIndentation`); Ctrl+] and Ctrl+[
  indent without it.
