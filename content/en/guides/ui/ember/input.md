# Input and keys

The browser says what the user wants, and the editor decides what becomes of it. Every key, every menu of the phone and every dictation
arrives as an intent, and a command carries it out.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/input "component: ember/input")

The list below the editor shows what happened to the last events. Type, press Ctrl+B, use the spell checker: some things a command does, and
some the browser does and the editor reads back.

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

```scala src=guides/ember/src/main/scala/guides/ember/demo/Watching.scala#input
/** What the editor did with each thing the browser announced. */
final class InputExample extends ElementComponent:
  val tagName = "div"

  private val bench =
    Workbench("Type, delete, press Enter, Ctrl+B or Ctrl+Z.\n\n- or Tab in a list\n- of two lines\n")
  private val log   = Property(Vector("Nothing yet."))

  private def named(intent: InputIntent): String = intent match
    case InputIntent.Unknown(key) => s"key $key"
    case known                    => known.toString

  private def describe(outcome: InputOutcome): String = outcome match
    case InputOutcome.TakenOver(intent)       => s"${named(intent)}: a command did it"
    case InputOutcome.Refused(intent, reason) => s"${named(intent)}: refused, $reason"
    case InputOutcome.LeftNative(intent)      => s"${named(intent)}: left to the browser"
    case InputOutcome.Imported(node, _)       => s"the browser's text was read into ${node.value}"
    case InputOutcome.Unimported(reason)      => s"the browser's change was taken back: $reason"
    case other                                => other.toString

  override def compose(): Unit =
    render(this) {
      val surface = child(Surface(bench, "Example document", tools =>
        Vector(tools.history, tools.marks, tools.lists)
      )) {}
      div { classes = "demo-result"; text(log.map(_.mkString("\n"))) {} }
      surface.browser.foreach { browser =>
        val outcomes = browser.input.onOutcome { outcome =>
          log.set((describe(outcome) +: log.get).take(8))
        }
        own(Subscription.onClose(outcomes.dispose()))
      }
    }

  override protected def onDispose(): Unit = bench.session.dispose()
```

## Three ways in

| Event | For |
|---|---|
| `beforeinput` | the rule: the browser says `InsertText`, `InsertParagraph`, `Delete` or `Format`, and the editor does it in its place |
| `input` | what the browser has done on its own, a correction for example; the text is read back |
| `keydown` | shortcuts only |

So text works with every keyboard, also with those that know no keys. If a command refuses, the browser must not do it either, and the page and
the document stay the same.

## Wiring it up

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

`bindings` translate intents into commands, `keyboard` translates shortcuts. Both are lists, and the first one whose command does not answer
`Pass` wins. That is why Tab first asks the table, then the code block, then the list.

| Binding | What it connects |
|---|---|
| `EditorBindings.everything` | history, lists and rich text with the intents |
| `EditorBindings.everythingKeyboard` | the shortcuts of the table below |
| `EditorBindings.tabIndentation` | Tab and Shift+Tab in code and lists |
| `TableBindings.tabNavigation`, `TableBindings.keyboard` | Tab from cell to cell, Escape |
| `LinkBindings.keyboardWith(dialog)` | Ctrl+K, with your dialog |

One of your own is a function: `KeyboardBindings.of { case Shortcut("m", true, true, false) => session => session.dispatch(…) }` for
Ctrl+Shift+M. The four values are the key, Ctrl or Cmd, Shift and Alt.

## The keys

| Key | Effect |
|---|---|
| Ctrl+B, Ctrl+I, Ctrl+U, Ctrl+E | strong, emphasis, underline, inline code |
| Shift+Enter | a line break in the same paragraph |
| Ctrl+Z, Ctrl+Shift+Z or Ctrl+Y | undo, redo |
| Ctrl+Shift+8, Ctrl+Shift+7 | bulleted list, numbered list |
| Ctrl+], Ctrl+[ | one level in, one level out |
| Ctrl+Shift+E | code block |
| Ctrl+Shift+K | remove the link |

On a Mac it is Cmd.

## Tab

Tab is the key that takes somebody without a mouse from one field to the next. An editor that keeps it is a trap. So Tab leaves the editor
unless you decide otherwise, and then there is always a way out:

| `TabPolicy` | |
|---|---|
| `LeavesEditor` | the default, also in the [control](control.md) |
| `IndentsUntilEscape` | Tab goes to the bindings; Escape and then Tab leaves the editor |

## Input methods

Japanese, Chinese and Korean are written in several steps, and an accent on many keyboards as well. Meanwhile the text on the page belongs to
the input method. The editor does not write there, takes no change from elsewhere, and reads the word when it is finished. It is one step of
undo.

A change that arrives in between is refused with `BusyPolicy.Reject` and waits with `BusyPolicy.Defer`. A change that has waited is a function
that runs afterwards on the document as it is then. `input.offer` hands one over. The [gate](extensions.md#a-gate-for-compositions) catches those
who do not ask.

## Read only

`input.setMode(EditorMode.ReadOnly)` ends the editing. The text can still be selected, copied and reached with Tab.

## A toolbar

`EditorToolbar` from `scala-ee-ui-ember-toolbar` is a bar of buttons with one stop for Tab. The arrow keys go from button to button, Home and End to
the first and the last. A button is an action: a command with its payload, and a function that says whether it is offered and pressed now.

<details><summary>Imports</summary>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Tools.scala#imports
import ember.editor.code.{CodeBlockNode, CodeCommands, CodeInfo}
import ember.editor.core.*
import ember.editor.history.HistoryCommands
import ember.editor.link.{LinkCommands, Links}
import ember.editor.list.{ListCommands, ListItemNode, ListKind, ListNode}
import ember.editor.richtext.*
import ember.editor.table.*
import ember.editor.toolbar.{CommandState, EditorDialogService, ToolbarAction, ToolbarGroup, ToolbarState}
```

</details>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Tools.scala#button
/** A button: a command with its payload, and the question whether it is offered and pressed now. */
def command[A](id: String, label: String, icon: String, what: EditorCommand[A], payload: A)(
    state: => CommandState
): ToolbarAction =
  val action = ToolbarAction.command(id, label, session, what, payload, () => state)
  action.copy(icon = Some(icon), activate = () => action.activate().map(_ => backToText()))
```

```scala src=guides/ember/src/main/scala/guides/ember/demo/Tools.scala#states
/** Offered while there is a caret or a selected text. */
def ready: CommandState =
  CommandState(available() && session.selection.exists(_.isInstanceOf[RangeSelection]))

/** The nodes the caret stands in, from the innermost outwards. */
private def around: Vector[EditorNode] = session.selection match
  case Some(range: RangeSelection) =>
    val document = session.document
    (range.focus.owner +: document.ancestorsOf(range.focus.owner)).flatMap(document.node)
  case _ => Vector.empty

/** Pressed while one of them is of this kind. */
def pressedIn(kind: PartialFunction[EditorNode, Boolean]): CommandState =
  ready.copy(pressed = Some(around.exists(kind.applyOrElse(_, _ => false)).toString))

/** Offered only while one of them is. */
def offeredIn(kind: PartialFunction[EditorNode, Boolean]): CommandState =
  CommandState(ready.enabled && around.exists(kind.applyOrElse(_, _ => false)))
```

```scala src=guides/ember/src/main/scala/guides/ember/demo/Tools.scala#marks
private def mark(id: String, label: String, icon: String, value: TextMark): ToolbarAction =
  command(id, label, icon, RichText.ToggleMark, value) {
    ToolbarState.mark(session.state, value, available())     // true, false or mixed
  }

def marks: ToolbarGroup = ToolbarGroup("Text", Vector(
  mark("bold", "Bold (Ctrl+B)", "format_bold", StandardMarks.Strong),
  mark("italic", "Italic (Ctrl+I)", "format_italic", StandardMarks.Emphasis),
  mark("code", "Code (Ctrl+E)", "code", StandardMarks.InlineCode)
))
```

The bar asks these functions after each commit. Where something changes that is not a commit, such as a switch to read only, `toolbar.refresh()`
tells it. `ToolbarState.mark` answers `true`, `false` or `mixed`, and a screen reader says so. `icon` is the name of a Material icon; without one
the button shows its label.

<!-- pages: written by docsSync -->

---

[← Server and browser](rendering.md) · [Contents](../../../SUMMARY.md) · [Reference →](../../../reference/index.md)
