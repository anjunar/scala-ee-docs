package guides.ember.demo

// #imports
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
// #imports

// #session
/** What every change publishes: one commit, whoever made it. */
final class SessionExample extends ElementComponent:
  val tagName = "div"

  private val bench = Workbench("Type here, or press a button.\n")
  private val log   = Property(Vector("No commit yet."))

  private def record(line: String): Unit = log.set((line +: log.get).take(6))

  override def compose(): Unit =
    val session = bench.session
    render(this) {
      child(Surface(bench, "Example document", tools => Vector(tools.history))) {}
      div {
        classes = "demo-actions"
        button("Two changes, one commit") {
          onClick { _ =>
            session.update(TransactionMeta.labelled("greeting")) { tx =>
              tx.dispatch(RichText.InsertText, "Hello ")
              tx.dispatch(RichText.InsertText, "you. ")
            }
          }
        }
        button("A change that fails") {
          onClick { _ =>
            val outcome = session.update { tx =>
              tx.dispatch(RichText.InsertText, "This is lost with the rest. ")
              tx.remove(NodeId("nowhere"))  // there is no such node: nothing is published
            }
            outcome.left.foreach(error => record(s"refused: ${error.getClass.getSimpleName}"))
          }
        }
      }
      div { classes = "demo-result"; text(log.map(_.mkString("\n"))) {} }
    }
    val commits = session.onCommit { commit =>
      val nodes   = commit.changes.changedNodes.size
      val what    = if commit.documentChanged then s"$nodes node(s)" else "the selection"
      val label   = commit.meta.label.fold("")(name => s" “$name”")
      val current = commit.current
      record(s"revision ${current.revision.value}, document ${current.documentRevision.value}: " +
        s"${commit.meta.origin}$label changed $what")
    }
    own(Subscription.onClose(commits.dispose()))

  override protected def onDispose(): Unit = bench.session.dispose()
// #session

// #unsaved
/** Moving the caret is no change: only the document's revision says that there is something to save. */
final class UnsavedExample extends ElementComponent:
  val tagName = "div"

  private val state   = Property("Nothing to save.")
  private val bench   = Workbench("A draft with **one** strong word.\n")
  private val saved   = Property(bench.session.state.documentRevision)
  private val current = Property(bench.session.state.documentRevision)

  override def compose(): Unit =
    render(this) {
      child(Surface(bench, "Draft", tools => Vector(tools.history, tools.marks))) {}
      div {
        classes = "demo-actions"
        button("Save") {
          disabled = computed(current() == saved())
          onClick { _ =>
            val stored = bench.json                           // what a request would carry
            saved.set(current.get)
            state.set(s"Saved ${stored.length} characters.")
          }
        }
        text(state) {}
      }
    }
    val commits = bench.session.onCommit { commit =>
      if commit.documentChanged then
        current.set(commit.current.documentRevision)
        state.set("Unsaved changes.")
    }
    own(Subscription.onClose(commits.dispose()))

  override protected def onDispose(): Unit = bench.session.dispose()
// #unsaved

// #selection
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
// #selection

// #input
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
// #input
