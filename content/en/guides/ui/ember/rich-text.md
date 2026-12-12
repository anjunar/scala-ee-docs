# Text and blocks

`RichText` brings what nearly every text needs: paragraphs, six levels of heading, quotes, breaks and five marks.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/rich-text "component: ember/rich-text")

Select a word and press a button, or Ctrl+B. Try it inside a quote, over the end of a paragraph, and with nothing selected.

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

## Marks

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#marks
val bench = Workbench("Select this **important sentence**.\n")
bench.select("this")
bench.session.dispatch(RichText.ToggleMark, StandardMarks.Emphasis)
assertEquals(bench.markdown, "Select *this* **important sentence**.\n")

bench.select("important sentence")
// all of it is strong: so it goes
bench.session.dispatch(RichText.ToggleMark, StandardMarks.Strong)
assertEquals(bench.markdown, "Select *this* important sentence.\n")
```

`StandardMarks` has `Strong`, `Emphasis`, `Underline`, `Strike` and `InlineCode`. A mark is a name, not a style: there is no way
to write a colour or a font into a document. If only a part of the selection has the mark, `ToggleMark` gives it to all of it;
if all of it does, it takes it away.

Inline code excludes the others, in both directions, because Markdown could not write both. Underline and strike have no form in
CommonMark. JSON and HTML store them, [the Markdown export reports them](markdown.md#what-markdown-cannot-say), and the
[control](control.md), whose value is Markdown, does not let them in.

With nothing selected the mark waits for the next letter:

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#typing-marks
bench.caretAfter("Select ")
// nothing selected: what is typed next
bench.session.dispatch(RichText.ToggleMark, StandardMarks.Strong)
assert(RangeFormatting.activeMarks(bench.session.state).contains(StandardMarks.Strong.markId))
bench.session.dispatch(RichText.InsertText, "all")
assertEquals(bench.markdown, "Select **all***this* important sentence.\n")
```

`RangeFormatting.activeMarks` is what a toolbar asks to show a button as pressed. A click somewhere else forgets a waiting mark.

Neighbouring texts with the same marks become one again by themselves. A document therefore has one form only, whatever the way
to it was, and two equal texts are equal as documents.

## Blocks

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#blocks
val bench   = Workbench("A title\n")
val session = bench.session
session.dispatch(RichText.SetHeading, Some(HeadingLevel.H2))
bench.caretAfter("title")
session.dispatch(RichText.InsertParagraph)  // Enter at the end of a heading: a paragraph
session.dispatch(RichText.InsertText, "One line,")
session.dispatch(RichText.InsertBreak, BreakKind.Hard)
session.dispatch(RichText.InsertText, "and another.")
session.dispatch(RichText.InsertParagraph)
session.dispatch(RichText.InsertText, "Said Ada.")
session.dispatch(RichText.Quote)
assertEquals(bench.markdown, "## A title\n\nOne line,\\\nand another.\n\n> Said Ada.\n")

session.dispatch(RichText.Unquote)
session.dispatch(RichText.InsertThematicBreak)
```

| Command | Payload |
|---|---|
| `RichText.InsertText` | the text, in place of the selection |
| `RichText.InsertParagraph` | none; what Enter does |
| `RichText.InsertBreak` | `BreakKind.Hard` or `Soft`; Shift+Enter makes a hard one |
| `RichText.DeleteBackward`, `DeleteForward` | none |
| `RichText.ToggleMark` | a `TextMark` |
| `RichText.SetHeading` | `Some(HeadingLevel.H2)`, or `None` for a paragraph |
| `RichText.Quote`, `Unquote` | none; a quote in a quote is possible |
| `RichText.InsertThematicBreak` | none; a horizontal rule |

A quote is a container with blocks in it, not a property of a paragraph. A hard break is a node, not a `\n` in the text, so the
caret can stand on either side of it, and HTML and Markdown know what was meant.

## Deleting

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#delete
val bench = Workbench("A family: 👨‍👩‍👧\n\nNext\n")
bench.caretAfter("👨‍👩‍👧")
// one character for a reader, eight for a String
bench.session.dispatch(RichText.DeleteBackward)
assertEquals(bench.markdown, "A family: \n\nNext\n")

bench.session.dispatch(RichText.DeleteForward)  // at the end: the next paragraph joins
assertEquals(bench.session.document.childrenOf(bench.session.document.rootId).size, 1)
```

A step is what a reader takes for one character. A family of three, a flag, a letter with an accent on it go as a whole,
although a `String` counts several. At the end of a block the next one joins. An image is deleted from either side like a letter.

## What is always true

Three repairs keep the surface usable. A document has at least one block, a block has at least one text, and empty texts that
are left over disappear. Without them an emptied document would have no place for the caret.

<!-- pages: written by docsSync -->

---

[← Extensions](extensions.md) · [Contents](../../../SUMMARY.md) · [Lists →](lists.md)
