# Lists

`ListExtension` adds bulleted and numbered lists, in as many levels as you like.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/lists "component: ember/lists")

Enter makes the next item, Enter in an empty one ends the list, and Backspace at the beginning moves the item one level out. Tab
and Shift+Tab change the level here; Escape and then Tab leaves the editor.

<details><summary>Imports</summary>

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#imports
import ember.editor.clipboard.{ClipboardData, ClipboardService}
import ember.editor.code.{CodeCommands, CodeInfo}
import ember.editor.core.*
import ember.editor.image.*
import ember.editor.link.{LinkCommands, LinkTarget, LinkUrlPolicy}
import ember.editor.list.{ListCommands, ListKind}
import ember.editor.richtext.*
import ember.editor.table.*
import guides.ember.demo.Workbench
```

</details>

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#lists
val bench   = Workbench("First\n\nSecond\n\nThird\n")
val session = bench.session
for word <- Vector("First", "Second", "Third") do
  bench.caretAfter(word)
  // and it joins the list above
  session.dispatch(ListCommands.ToggleList, ListKind.Unordered)
assertEquals(bench.markdown, "- First\n- Second\n- Third\n")

bench.caretAfter("Second")
session.dispatch(ListCommands.Indent)       // into the item above it
assertEquals(bench.markdown, "- First\n  - Second\n- Third\n")
session.dispatch(ListCommands.Outdent)

session.dispatch(RichText.InsertParagraph)  // Enter: a new item
session.dispatch(RichText.InsertParagraph)  // Enter in an empty one: the list ends
session.dispatch(RichText.InsertText, "Outside")
assertEquals(bench.markdown, "- First\n- Second\n\nOutside\n\n- Third\n")
```

| Command | What it does |
|---|---|
| `ListCommands.ToggleList` | makes a list of the selected blocks, changes its kind, or dissolves it; payload `ListKind.Unordered` or `Ordered` |
| `ListCommands.Indent` | the item goes into the one above it; the first one has none above it, and stays |
| `ListCommands.Outdent` | one level out; at the top level out of the list |

## What an item holds

An item holds blocks: a paragraph, a second paragraph, a quote, another list. Press Enter and then Backspace in the example to see
the paragraph join.

```text
list
  item
    paragraph "First item"
    list
      item
        paragraph "Nested"
  item
    paragraph "Second item"
```

Two properties are stored and not guessed: the number a list starts with, and whether it is `tight`, without space between its
items. So a Markdown list that starts with 3 starts with 3 after it was edited.

## Moving instead of building anew

Indent and outdent *move* nodes. The text in the item keeps its id, so the caret stays in the same word, and a
[remembered place](session.md#a-place-to-remember) too. If you take an item out of the middle, what follows it goes into a second
list behind it, and a numbered one goes on counting.

## What repairs itself

| Situation | Repair |
|---|---|
| a block directly in a list, after a paste for example | gets an item around it |
| an item without a block | gets a paragraph |
| two lists of the same kind next to each other | become one |
| a list without items | disappears |

## Keys

Ctrl+Shift+8 and Ctrl+Shift+7 switch bullets and numbers, Ctrl+] and Ctrl+[ change the level. On Tab the level changes only if the
editor was [told to do so](input.md#tab).

<!-- pages: written by docsSync -->

---

[← Text and blocks](rich-text.md) · [Contents](../../../SUMMARY.md) · [Links →](links.md)
