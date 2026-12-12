# The clipboard

A copy writes three formats at once, and a paste reads the best of them. Everything that comes from outside goes through the same
checks as the rest.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/clipboard "component: ember/clipboard")

Copy with Ctrl+C and paste into a mail or a text editor: the first takes the HTML, the second the plain text. Then copy something from
another page and paste it here.

<details><summary>Imports</summary>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Formats.scala#imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.forms.TextAreaInput
import com.anjunar.scalaee.ui.forms.TextAreaInput.textAreaInput
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{addClass, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.TextComponent.text
import ember.editor.clipboard.ClipboardService
import ember.editor.core.NodeId
import ember.editor.html.{HtmlImport, RenderProfile}
import ember.editor.json.DocumentJson
import ember.editor.markdown.{LossPolicy, MarkdownCodec, MarkdownProfile}
import ember.editor.standard.{StandardHtmlImport, TableSupport}
import ember.editor.ui.DocumentView
```

</details>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Formats.scala#clipboard
/** What a copy puts on the clipboard: the selection in several formats, the richest for this editor. */
final class ClipboardExample extends ElementComponent:
  val tagName = "div"

  private val bench = Workbench("Copy this **formatted phrase** to the next line.\n\nPaste here.\n")
  private val shown = Property("Nothing copied yet.")

  override def compose(): Unit =
    val clipboard = ClipboardService(bench.session, bench.clipboard)
    render(this) {
      child(Surface(bench, "Example document", tools =>
        Vector(tools.history, tools.marks), shown.set
      )) {}
      div {
        classes = "demo-actions"
        button("Select the phrase") { onClick(_ => bench.select("formatted phrase")) }
        button("Show what a copy writes") {
          onClick { _ =>
            shown.set(clipboard.copy() match
              case Left(error) => error.message
              case Right(data) =>
                data.formats.map((mime, value) => s"$mime\n  ${value.take(400)}").mkString("\n\n")
            )
          }
        }
        button("Paste it behind “here”") {
          onClick { _ =>
            clipboard.copy().foreach { data =>
              bench.caretAfter("Paste here")
              clipboard.paste(data)                            // one step for undo
            }
          }
        }
      }
      div { classes = "demo-result"; text(shown) {} }
    }

  override protected def onDispose(): Unit = bench.session.dispose()
```

## The formats

| Type | For |
|---|---|
| `application/x-ember-editor+json` | this editor, and others with the same profile; everything survives, ids are new |
| `text/html` | other programs; the HTML of the document, without anything of the editor |
| `text/plain` | the words; paragraphs on lines of their own |

```scala src=guides/ember/src/main/scala/guides/ember/demo/Workbench.scala#clipboard
val clipboard = ClipboardCodec(
  profile = "guides/1",  // fragments of another application's profile are not read as ours
  schema = resolved.schema,
  json = codecs,
  html = html,
  htmlImport = StandardHtmlImport.everything(links, media).withRules(TableSupport.htmlImport*),
  atomText = feature.plain.applyOrElse(_, _ => "\uFFFC")
)
```

`profile` names the application. A fragment from another one is not taken as JSON, even if it looks like it; its HTML is. `atomText` says
what an image or a [mention](custom-nodes.md) is called in plain text.

## Without a browser

`ClipboardService` is the whole of it without the events, for a test or a button of your own:

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#clipboard
val bench     = Workbench("Copy this **formatted phrase**.\n\nPaste here.\n")
val clipboard = ClipboardService(bench.session, bench.clipboard)
bench.select("formatted phrase")
val data = clipboard.copy().toOption.get
assertEquals(data.formats.keySet, Set("application/x-ember-editor+json", "text/html", "text/plain"))
assertEquals(data.get("text/html"), Some("<p><strong>formatted phrase</strong></p>"))

bench.caretAfter("Paste here")
clipboard.paste(data)
assertEquals(bench.markdown, "Copy this **formatted phrase**.\n\nPaste here**formatted phrase**.\n")
```

Pasting into the middle of a text splits it and puts the parts together again, and a list item pasted into a list becomes an item of it. All
of it is one transaction and one step of undo. If the result would not be a valid document, nothing is pasted.

## HTML from somewhere else

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#paste-html
val html    = "<p onclick='x()'>from <b>a page</b><script>x()</script></p>"
val foreign = ClipboardData(Map("text/html" -> html))
val pasted  = clipboard.paste(foreign).toOption.get
assertEquals(pasted.mime, "text/html")    // the richest format that could be read
assertEquals(pasted.diagnostics.size, 2)  // the script and the attribute are gone
assert(bench.markdown.contains("from **a page**"))
```

The document can only hold what it has node types for, so there is no cleaning that could miss something. What was left out is in
`diagnostics` ([HTML](html.md#from-html)). Addresses pass the policies for links and images.

A paste is limited: 1 MiB of text for each format, 20,000 nodes, 64 levels. If the richest format cannot be read, the next one is tried.

## In the browser

`BrowserClipboardController` connects copy, cut, paste, drag and drop with the session, as `BrowserSide` on
[the page before](selection.md#in-the-browser) shows. Dragging within the editor moves the nodes themselves, with Ctrl it copies. A cut only
deletes after the clipboard has taken the data.

Files do not become text. The controller hands them to its `files` callback, with the place where they were dropped, and an application
starts its upload there. The [control](images.md#uploading) does that already.

`report` receives every failure and every loss.

<!-- pages: written by docsSync -->

---

[← The selection](selection.md) · [Contents](../../../SUMMARY.md) · [Nodes of your own →](custom-nodes.md)
