# Undo and redo

`History` remembers the states of a session and brings them back, the text and the selection together. The browser's own undo is not
used.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/history "component: ember/history")

Type a sentence, make a word bold, type on, and press Ctrl+Z a few times. The letters typed in one go come back at once, the bold
word by itself.

<details><summary>Imports</summary>

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#imports
import ember.editor.core.*
import ember.editor.history.HistoryCommands
import ember.editor.list.{ListCommands, ListKind}
import ember.editor.richtext.*
import guides.ember.demo.*
```

</details>

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#history
val bench = Workbench("Edit this **sentence**.\n")
bench.select("this")
bench.session.dispatch(RichText.InsertText, "that")
assert(bench.history.canUndo)

val before = bench.session.state.documentRevision
bench.session.dispatch(HistoryCommands.Undo)
assertEquals(bench.markdown, "Edit this **sentence**.\n")
// an earlier text, a new revision
assert(bench.session.state.documentRevision.value > before.value)
assert(bench.session.selection.exists { case range: RangeSelection => !range.isCollapsed })

assertEquals(bench.history.redo(), Right(true))
assertEquals(bench.markdown, "Edit that **sentence**.\n")
assertEquals(bench.history.redo(), Right(false))                       // nothing left
```

`canUndo` and `canRedo` are for the buttons. `reset()` forgets everything. Undo is a commit like any other: listeners hear of it, the
revision grows, and whoever watches for something to save sees a change.

## What one step is

| Change | Step |
|---|---|
| letters typed one after the other | one, as long as no more than half a second lies between them |
| Backspace several times, Delete several times | one each |
| a mark, Enter, a list, a paste | one of its own |
| a word an input method composed | one, whatever it took |
| moving the caret | none, but the next letter starts a new one |

This is read from what has changed, not from what a command says about itself. An application can bracket several changes:

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#groups
val bench = Workbench("Start\n")
bench.caretAfter("Start")
for letter <- " here" do bench.session.dispatch(RichText.InsertText, letter.toString)
assertEquals(bench.history.state.undo.size, 1)  // typed in one go: one step

bench.history.beginGroup(Some("signature"))
bench.session.dispatch(RichText.InsertParagraph)
bench.session.dispatch(RichText.InsertText, "Ada")
bench.session.dispatch(RichText.Quote)
bench.history.endGroup()
assertEquals(bench.history.state.undo.size, 2)  // three changes, one step
bench.history.undo()
assertEquals(bench.markdown, "Start here\n")
```

Or it says with a single transaction what should become of it:

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#policy
// cannot be undone
val quiet = TransactionMeta(history = Some(HistoryPolicy.Ignore))
bench.session.dispatch(quiet)(RichText.InsertText, "!")
assertEquals(bench.history.state.undo.size, 1)

bench.reset()  // an import: Origin.Import
assert(!bench.history.canUndo)
```

| `HistoryPolicy` | |
|---|---|
| `Push` | a step of its own, even if it would have joined the last one |
| `Merge` | joins the last one |
| `Ignore` | cannot be undone |

A transaction with `Origin.Import` starts the history anew, because the states before belong to another text.
`HistoryConfig(resetOnImport = false)` turns that off.

## Limits

`HistoryConfig(limits = HistoryLimits(…))` takes `maxEntries`, 200 steps by default, `mergeWindowMillis`, 500, and
`maxRetainedBytes`, 8 MiB. The last is an estimate of what the steps hold in addition. Two states share all the nodes that are the
same, so a hundred steps in a long text cost little more than the paragraphs that were changed.

<!-- pages: written by docsSync -->

---

[← Tables](tables.md) · [Contents](../../../SUMMARY.md) · [The selection →](selection.md)
