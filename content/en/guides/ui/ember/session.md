# The session

A session holds the current document and its selection. It is the one place where something changes, and every change is a
transaction with a commit at its end.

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

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/session "component: ember/session")

```scala src=guides/ember/src/main/scala/guides/ember/demo/Watching.scala#session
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
```

Type a few letters and move the caret: each is a commit. "Two changes" makes one commit out of two changes. "One that fails"
inserts a text and then removes a node that is not there, and the text does not change at all.

## A transaction

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#update
val bench   = Workbench("Hello\n")
val session = bench.session
val text    = session.document.inDocumentOrder.collectFirst { case node: TextNode => node.id }.get

val commit = session.update { tx =>
  tx.spliceText(text, 5, 0, ", Ember")
  tx.select(RangeSelection.caret(Point.textAfter(text, 12)))
}.toOption.get  // one commit for both
assertEquals(bench.markdown, "Hello, Ember\n")
assert(commit.documentChanged && commit.selectionChanged)
```

Inside the block `tx` already shows the new state, so the second step can build on the first. Nobody else sees it before the
block is over. `update` answers with the `Commit`, or with the reason why there is none:

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#latched
val failed = session.update { tx =>
  tx.spliceText(text, 0, 5, "Bye")
  tx.remove(NodeId("ghost"))      // fails: so does the whole transaction
  tx.spliceText(text, 0, 0, "?")  // not looked at any more
}
assertEquals(failed.left.map(_.getClass.getSimpleName), Left("OperationFailed"))
assertEquals(bench.markdown, "Hello, Ember\n")
```

The first failure decides. Every later call in the block answers with the same error, so you can write a transaction as a
sequence of steps and look at the result once, at the end. An exception does the same and is then thrown to the caller; the
session is as it was.

## Commands

A command is a wish with a type: `RichText.ToggleMark` takes a mark, `ListCommands.Indent` takes nothing. The session looks for
somebody who can do it.

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#dispatch
val strong = session.update { tx =>
  // in a transaction with other things
  tx.dispatch(RichText.ToggleMark, StandardMarks.Strong)
  tx.dispatch(RichText.InsertText, "So: ")
}
assert(strong.isRight)
val quoted = session.dispatch(RichText.Quote)  // or in one of its own
assert(quoted.exists(_.wasHandled))
assertEquals(bench.markdown, "> **So:&#32;**Hello, Ember\n")
```

Handlers are asked in the order of their priority, from `Critical` over `High`, `Normal` and `Low` to `Fallback`, until one
answers `Handled`. One that is not concerned answers `Pass` and must not have changed anything. That is how lists get at the
Enter key before paragraphs do, and how you can step in:

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#register
val bench  = Workbench("- one\n- two\n")
val toggle = ListCommands.ToggleList
val locked = bench.session.register(toggle, CommandPriority.High) { (scope, kind) =>
  if kind == ListKind.Ordered then CommandResult.Handled  // taken, and nothing done
  else CommandResult.Pass                                 // the list's own handler is next
}
bench.caretAfter("one")
bench.session.dispatch(toggle, ListKind.Ordered)
assertEquals(bench.markdown, "- one\n- two\n")
locked.dispose()
```

## Commits

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#listen
val bench  = Workbench("Hello\n")
var titles = Vector.empty[String]
val listening = bench.session.onCommit { commit =>
  if commit.documentChanged then
    titles :+= commit.meta.label.getOrElse(commit.meta.origin.toString)
}
bench.session.dispatch(RichText.InsertText, "Oh. ")
bench.session.update(TransactionMeta.labelled("signature")) { tx =>
  tx.dispatch(RichText.InsertText, "P.")
}
assertEquals(titles, Vector("User", "signature"))
listening.dispose()  // and it hears no more
```

| | |
|---|---|
| `previous`, `current` | the states before and after: document, selection, fields |
| `documentChanged`, `selectionChanged` | what it was about |
| `changes` | the ids of the nodes that were created, updated, removed or moved |
| `mapping` | where the places of the old document are now |
| `meta` | the origin (`User`, `Import`, `History`, `System` or `Remote`), a label, tags |

A state counts twice. `revision` grows with every commit, `documentRevision` only when the text has changed.

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#revisions
val before = session.state
session.update(_.select(RangeSelection.caret(Point.textAfter(text, 0))))
assertEquals(session.state.revision.value, before.revision.value + 1)
assertEquals(session.state.documentRevision, before.documentRevision)  // nothing to save
```

So the question whether there is something to save compares two numbers:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/session#commits "component: ember/unsaved")

```scala src=guides/ember/src/main/scala/guides/ember/demo/Watching.scala#unsaved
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
```

Undo also makes a new revision. If you save, change a word and undo it, the example says that there is something to save,
although the text is the same. That is the safe side.

> A listener hears of the commit before the view has drawn it. `DocumentView.onProjected` reports when it has. A listener that
> throws does not stop the others: its error goes to `session.onError`.

## A listener that changes something

While a commit is being published, the session takes no other: everybody must see the same order. `enqueueUpdate` puts the
change behind it.

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#enqueue
val bench    = Workbench("Hello\n")
var answered = false
bench.session.onCommit { _ =>
  if !answered then
    answered = true
    val now = bench.session.update(_ => ())  // a commit is being published
    assertEquals(now, Left(UpdateError.NestedUpdate))
    // this runs after it
    bench.session.enqueueUpdate(_.dispatch(RichText.InsertText, " World"))
}
bench.caretAfter("Hello")
assertEquals(bench.markdown, "Hello World\n")
```

## A place to remember

Somebody opens a dialog, an upload is on its way, and meanwhile the text goes on. A `Bookmark` is a place at a revision, and
the session knows how to carry it forward:

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#bookmark
val bench   = Workbench("Image here: .\n")
val session = bench.session
val text    = session.document.inDocumentOrder.collectFirst { case node: TextNode => node.id }.get
val place   = Bookmark(Point.textAfter(text, 12), session.state.revision)

bench.select("Image here")  // meanwhile the user goes on writing
session.dispatch(RichText.InsertText, "A picture")

val now = session.mappingSince(place.revision).flatMap(place.resolve)
assertEquals(now, Right(Point.textAfter(text, 11)))
```

The session keeps the mappings of the last 64 commits, `sessionConfig(mappingRetention = …)` says how many. An older bookmark
answers with `ExpiredBookmark` instead of a wrong place.

<!-- pages: written by docsSync -->

---

[← The document](document.md) · [Contents](../../../SUMMARY.md) · [Extensions →](extensions.md)
