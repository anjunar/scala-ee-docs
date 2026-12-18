# The selection

The selection is part of the session's state, not of the browser. Code reads it, sets it and tests it without a page.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/selection "component: ember/selection")

Select something with the mouse, from right to left as well, or drag over the cells. The buttons do the same from code.

<details><summary>Imports</summary>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Watching.scala#imports
import com.anjunar.scalaee.property.{Property, Subscription, computed}
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Button.{button, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.TextComponent.text
import ember.editor.browser.InputOutcome
import ember.editor.core.*
import ember.editor.input.InputIntent
import ember.editor.richtext.{RichText, StandardMarks}
import ember.editor.table.TableSelection
```

</details>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Watching.scala#selection
/** The selection is part of the session's state: code reads it and sets it as the mouse does. */
final class SelectionExample extends ElementComponent:
  val tagName = "div"

  private val bench = Workbench(
    "Select **part of this sentence** and change its mark.\n\n| A | B |\n| --- | --- |\n| One | Two |\n"
  )
  private val shown = Property("")

  private def describe(document: Document, selection: Option[Selection]): String =
    def place(point: Point) = s"${point.owner.value} at ${point.offset}"
    selection match
      case None                                             => "nothing selected"
      case Some(range: RangeSelection) if range.isCollapsed => s"a caret in ${place(range.focus)}"
      case Some(range: RangeSelection)                      =>
        val direction = range.direction(document).toString.toLowerCase
        s"from ${place(range.anchor)} to ${place(range.focus)}, $direction"
      case Some(cells: TableSelection)                      =>
        s"cells from ${cells.anchor.value} to ${cells.focus.value}"
      case Some(other)                                      => other.toString

  override def compose(): Unit =
    render(this) {
      child(Surface(bench, "Example document", tools => Vector(tools.history, tools.allMarks))) {}
      div {
        classes = "demo-actions"
        button("Select “this sentence”") { onClick(_ => bench.select("this sentence")) }
        button("Caret behind “Select”") { onClick(_ => bench.caretAfter("Select")) }
        button("Emphasise the selection") {
          onClick(_ => bench.session.dispatch(RichText.ToggleMark, StandardMarks.Emphasis))
        }
        button("No selection") { onClick(_ => bench.session.update(_.setSelection(None))) }
      }
      div { classes = "demo-result"; text(shown) {} }
    }

    def refresh(): Unit = shown.set(describe(bench.session.document, bench.session.selection))
    refresh()
    val commits = bench.session.onCommit(_ => refresh())
    own(Subscription.onClose(commits.dispose()))

  override protected def onDispose(): Unit = bench.session.dispose()
```

`select` and `caretAfter` look for the words and set the selection in a transaction:

```scala src=guides/ember/src/main/scala/guides/ember/demo/Workbench.scala#select
/** Selects the first text that has these words, as a reader does with the mouse. */
def select(words: String): Unit =
  position(words).foreach { (text, start) =>
    session.update(_.select(RangeSelection(
      Point.textAfter(text.id, start),
      Point.textBefore(text.id, start + words.length)
    )))
  }

/** Sets the caret behind the first text that has these words. */
def caretAfter(words: String): Unit =
  position(words).foreach { (text, start) =>
    session.update(_.select(RangeSelection.caret(Point.textAfter(text.id, start + words.length))))
  }

private def position(words: String): Option[(TextNode, Int)] =
  session.document.inDocumentOrder.collectFirst {
    case text: TextNode if text.text.contains(words) => text -> text.text.indexOf(words)
  }
```

## Kinds of selection

| | |
|---|---|
| `RangeSelection(anchor, focus)` | from where it began to where it ends now; a caret if both are the same |
| `NodeSelection(nodes)` | whole nodes, an image for example |
| `TableSelection(table, anchor, focus)` | a rectangle of cells, from the [table module](tables.md#selecting-cells) |

`ordered(document)` gives the two ends of a range in the order of the text. The range itself keeps its direction, because Shift and an
arrow key go on from `focus`.

## Places

`Point.textAfter(node, 5)` is the place before the sixth character of a text, `Point.childrenAfter(parent, 1)` the one behind the first
child. Characters are counted as in a `String` and in the DOM.

`After` and `Before` say what the place holds on to if something is inserted exactly there. A place *after* moves behind the new text, a
place *before* stays in front of it. `Workbench.select` uses one of each, so the selection does not grow at its edges.

Every commit carries the selection along. If its text is deleted, it goes to the nearest place that is left.

## In the browser

`SelectionPort` connects the two sides. What the user selects comes into the session, and what the session selects is shown. A change in
the background never takes the focus: the selection is only written if the editor has it. `WriteIntent.Explicit` is for the moment after
a click on a button of your own:

```scala src=guides/ember/src/main/scala/guides/ember/demo/Surface.scala#browser
/** The browser's half of an editor: it reads the selection and the input of a rendered document and
  * writes the selection back. On the server there is none of it.
  */
final class BrowserSide(
    bench: Workbench,
    view: DocumentView,
    element: dom.HTMLElement,
    report: String => Unit
):
  private val session = bench.session

  val selection: SelectionPort = SelectionPort.detached(session, view, element)

  val input: BrowserInputController = BrowserInputController.detached(
    session,
    view,
    selection,
    bindings = EditorBindings.everything,      // what the browser wants done, as commands
    // Tab: to the next cell, in code and lists it indents
    keyboard = TableBindings.tabNavigation ++
      EditorBindings.tabIndentation ++ EditorBindings.everythingKeyboard ++ TableBindings.keyboard,
    tabPolicy = TabPolicy.IndentsUntilEscape,  // Escape, then Tab leaves the editor
    mode = EditorMode.Editable,
    // what the view is compared with after a native change
    semantics = Some(bench.html),
    // a change from outside waits for a running composition
    busyPolicy = BusyPolicy.Defer
  )
  bench.compositions.bind(input)

  private val clipboard = BrowserClipboardController(session, selection, input, bench.clipboard,
    report = _.left.foreach(error => report(error.message)))

  // a composed word is one undo step
  private val grouping  = HistoryBindings.groupCompositions(input, bench.history)
  private var colours   = Option.empty[CodeDecorations]
  private var cells     = Option.empty[TableSelectionView]

  def ready: Boolean = input.mode == EditorMode.Editable && input.state == ControllerState.Ready

  /** After a click on a button: the focus, and the caret where it was in the text. */
  def backToText(): Unit =
    selection.scope.focus()
    selection.write(session.selection, WriteIntent.Explicit)

  /** Called once hydration has claimed the page: before that the text nodes are not this editor's. */
  def attach(): Unit =
    selection.attach()
    input.attach()
    colours = Some(CodeDecorations.attach(session, view))
    cells = Some(TableSelectionView.attach(session, view, selection))

  def dispose(): Unit =
    cells.foreach(_.dispose())
    colours.foreach(_.dispose())
    clipboard.dispose()
    grouping.dispose()
    input.dispose()
    bench.compositions.release()
    selection.dispose()
```

`backToText` is that moment. `FocusController` does the same for dialogs: `capture()` when one opens, `restore(bookmark,
FocusIntent.IfItWasOurs)` when it closes.

<!-- pages: written by docsSync -->

---

[← Undo and redo](history.md) · [Contents](../../../SUMMARY.md) · [The clipboard →](clipboard.md)
