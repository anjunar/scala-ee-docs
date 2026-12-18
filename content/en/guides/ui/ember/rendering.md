# Server and browser

The server sends the finished document, and the browser takes it over instead of building it again. The reader sees the text at once, and
the editor becomes live in the same elements.

<details><summary>Imports</summary>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Surface.scala#imports
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.browser.{DomNodes, Rendering}
import com.anjunar.scalaee.ui.component.Runtime
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.setAttribute
import com.anjunar.scalaee.ui.html.ClassDsl.{addClass, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import ember.editor.browser.*
import ember.editor.browsersupport.{EditorBindings, HistoryBindings, TableBindings, TableSelectionView}
import ember.editor.clipboard.BrowserClipboardController
import ember.editor.codehighlighting.CodeDecorations
import ember.editor.input.{BusyPolicy, ControllerState, EditorMode, TabPolicy, WriteIntent}
import ember.editor.toolbar.{EditorDialogService, EditorToolbar, ToolbarGroup}
import ember.editor.ui.DocumentView
import org.scalajs.dom
```

</details>

## Only to read

An article that nobody edits needs no session, no view and no JavaScript:

```scala src=guides/ember/src/main/scala/guides/ember/Headless.scala#formats
def markdown(document: Document): String =
  MarkdownCodec.encode(document, MarkdownSupports.everything(), LossPolicy.Strict) match
    case Right(encoded) => encoded.source
    case Left(error)    => sys.error(error.render)  // Strict refuses to lose anything

def html(document: Document): String =
  // the server's HTML, which the browser claims
  DocumentView.renderToHtml(document, ParagraphSupport.views)
```

`renderToHtml` takes a document, not a session, because there is nothing else in a page: no caret, no undo, no focus.

## To edit

```scala src=guides/ember/src/main/scala/guides/ember/demo/Surface.scala#surface
/** A document to edit: a toolbar, the place for its questions, and the document's view. */
final class Surface(
    bench: Workbench,
    label: String,
    tools: Tools => Vector[ToolbarGroup],
    report: String => Unit = _ => ()
) extends ElementComponent:
  val tagName = "div"

  private var view: DocumentView        = null
  private var side: Option[BrowserSide] = None

  val readOnly = Property(false)

  def browser: Option[BrowserSide] = side

  override def compose(): Unit =
    addClass("scalajs-ui-editor")  // the look of the controls' editor
    val service = EditorDialogService(
      bench.session, bench.generator, () => side.exists(_.ready), bench.links, bench.media
    )
    own(Subscription.onClose(service.dispose()))
    val back    = () => side.foreach(_.backToText())
    val asking  = AskForm(service, back)
    val offered = Tools(bench, () => side.exists(_.ready), back, asking, service)

    render(this) {
      val bar = div { classes = "scalajs-ui-editor__toolbar" }
      child(asking) {}
      val paper = div { classes = "scalajs-ui-editor__surface" }
      paper.setAttribute("aria-label", label)

      // the same on the server and in the browser
      view = DocumentView.mountChild(bench.session, paper, bench.views)
      if Rendering.isBrowser then
        val element = DomNodes.raw(paper.host).asInstanceOf[dom.HTMLElement]
        side = Some(BrowserSide(bench, view, element, report))

      val toolbar = EditorToolbar(bench.session, side.map(_.selection).orNull, Vector.empty,
        name = "Edit the text", groups = tools(offered))
      Runtime.mount(toolbar, bar)

      side.foreach { browser =>
        own(readOnly.onChange { (_, locked) =>
          browser.input.setMode(if locked then EditorMode.ReadOnly else EditorMode.Editable)
          toolbar.refresh()        // no commit tells it
        })
        Rendering.afterHydration {
          browser.attach()
          toolbar.refresh()
        }
      }
    }

  override protected def onDispose(): Unit =
    side.foreach(_.dispose())
    if view != null then view.dispose()
```

The same `compose` runs on the server and in the browser. `DocumentView.mountChild` puts the document into the tree as components, one for each
node. On the server they are written as HTML. In the browser [hydration](../rendering.md) walks over that HTML and finds its elements
again. `Rendering.afterHydration` is the moment from which the text belongs to the editor, and only then do the selection, the input and the
colours start.

A view without an application around it has its own root: `DocumentView.mount(session, new DomRoot(element), views)`.

## What happens to a change

A commit does not draw anything by itself. The view reads what it was about and touches only that: a letter changes a piece of one text
node, a moved paragraph moves its element, and what has not changed is not looked at. `view.onProjected` reports the revision that is on
the screen, and `view.componentFor(id)` gives the component of a node.

Not everything that happens is a command. A dictation, a correction, an extension of the browser write into the page directly. The editor reads
the text back, and if the page no longer fits the document, the part is built anew *from the document*. The document is never repaired from the
page.

## A field in a page that is slow

Somebody may type in the text area before the script has run. Four things make sure that nothing of it is lost:

| | |
|---|---|
| the value | is read from the text area as it is now, not from what the server had sent |
| the caret | is taken over if the text area had the focus, and only then |
| a word an input method is composing | is waited for |
| HTML that does not fit the document | is built anew; the text area stays until that is done |

The [control](control.md) does all this. `EditorActivation` and `EditorHydration` in `scala-ee-ui-ember-browser` are for those who do it themselves.

## A value for the rest of the page

`EditorProperties` turns what a session knows into properties, for a word count or a button somewhere else:

| | |
|---|---|
| `EditorProperties.document(session)` | the document |
| `EditorProperties.selection(session)` | the selection |
| `EditorProperties.derived(session)(state => …)` | anything computed from the state |

Each comes with a subscription to close, `own(Subscription.onClose(…))` in a component. They can only be read. Whoever wants to change something
sends a command.

## What the page loads

| Part | Needed for |
|---|---|
| core, rich text, the node types | everything |
| `-ui`, `-browser`, `-browser-support` | a live editor |
| `-toolbar`, `-clipboard`, `-code-highlighting` | if you use them |
| `-json`, `-markdown`, `-html` | the formats you read or write in the browser |

The linker takes only what is reached. A page without tables does not load them if no code names `TableSupport`.

<!-- pages: written by docsSync -->

---

[← HTML](html.md) · [Contents](../../../SUMMARY.md) · [Input and keys →](input.md)
