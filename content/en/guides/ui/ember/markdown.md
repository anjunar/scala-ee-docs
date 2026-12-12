# Markdown

`MarkdownCodec` turns a text into a document and a document into a text, without HTML in between. What Markdown cannot say is reported and
never dropped in silence.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/markdown "component: ember/markdown")

On the left is a text as somebody might have written it, on the right what the editor makes of it when it writes it back. Lines with an
exclamation mark say what did not get through.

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

```scala src=guides/ember/src/main/scala/guides/ember/demo/Formats.scala#markdown
final class MarkdownReader extends Reader("Markdown source",
      "Markdown\n========\n\n* one  \n* __two__\n\n<u>raw</u> and [bad](javascript:alert)\n"):
  private val bench = Workbench("")

  protected def read(source: String): String =
    val rules = bench.markdownRules
    MarkdownCodec.decode(source, bench.resolved.schema, rules, bench.generator, NodeId("document"),
      MarkdownProfile.commonMarkSafeWithTables) match
      case Left(error)    => error.render
      case Right(decoded) =>
        val again  = MarkdownCodec.encode(decoded.document, rules, LossPolicy.AllowLossy)
        val losses = decoded.diagnostics.map(note => s"! ${note.render}")
        (again.fold(_.render, _.source) +: losses).mkString("\n")
```

## What it reads

CommonMark 0.31.2. The parser gets 651 of the 652 examples of the official suite right, character by character. The missing one uses a rare
character reference, `&Dcaron;`: of the 2231 names HTML knows, about 150 are built in, and an unknown one stays as it is.

| `MarkdownProfile` | |
|---|---|
| `commonMarkSafe` | all of CommonMark; raw HTML is shown as text and never becomes HTML |
| `commonMarkSafeWithTables` | with the tables GitHub has |
| `untrustedPaste` | the same rules, with limits for a text somebody else has sent |
| `blocksOnly` | paragraphs and headings without what is in them, for a table of contents |

There are no invalid Markdown texts, so `decode` fails only for other reasons: a text too large or nested too deep, a rule that is missing,
a document the schema does not allow. The limits count steps as well as size, because a short line can be made so that a parser works on it
for a long time.

## What it writes

Writing has one style. Whoever used `*` for a list finds `-` afterwards; what the text says is the same.

<details><summary>Imports</summary>

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#imports
import ember.editor.core.*
import ember.editor.html.{HtmlAttribute, HtmlImport, HtmlLoss}
import ember.editor.json.*
import ember.editor.markdown.*
import ember.editor.richtext.{RichText, StandardMarks}
import ember.editor.standard.{StandardHtmlImport, StandardJsonSupport}
import ember.editor.ui.DocumentView
import guides.ember.demo.*
```

</details>

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#canonical
val bench = Workbench("Title\n=====\n\n* one\n* two\n\n__strong__  \nnext line\n")
assertEquals(bench.markdown, "# Title\n\n- one\n- two\n\n**strong**\\\nnext line\n")
```

A document that is written and read again is the same document. Characters that would mean something get a backslash, but only where they would.

## What Markdown cannot say

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#losses
val bench = Workbench("A word.\n")
bench.select("word")
// Markdown has no underline
bench.session.dispatch(RichText.ToggleMark, StandardMarks.Underline)

val document = bench.session.document
val strict   = MarkdownCodec.encode(document, bench.markdownRules, LossPolicy.Strict)
// no text at all
assert(strict.left.exists(_.isInstanceOf[MarkdownError.WouldLose]))

val lossy = MarkdownCodec.encode(document, bench.markdownRules, LossPolicy.AllowLossy).toOption.get
assertEquals(lossy.source, "A word.\n")
assertEquals(lossy.losses.size, 1)  // and what is missing in it
```

| In the document | In Markdown |
|---|---|
| underline, strike | the words, without the mark |
| an image's width, height and id | the image |
| a table without a header row | the first row becomes the header |
| several paragraphs in one cell | their words in one line |
| a list or a code block in a cell | nothing |

`LossPolicy.Strict` gives no text in such a case, `AllowLossy` gives one and the list of what is missing. Which is right depends on what the
text is for. Whoever *stores* Markdown takes `Strict`, or a form field that refuses the change in the first place, as the
[control](control.md) does. Whoever offers a download takes `AllowLossy` and shows the list.

## Rules

Markdown and the document do not know each other. Between them stand rules, and an application picks them:

| | |
|---|---|
| `MarkdownSupports.everything(links, media)` | all the standard types, with the policies for addresses |
| `TableSupport.markdownRules` | tables |
| `MarkdownSupport.of(rule)` | [one of your own](custom-nodes.md#json-and-markdown) |

There are three kinds. A `MarkdownBlockRule` makes a node of a block, a `MarkdownInlineRule` one of something in a line, and a
`MarkdownMarkRule` a mark: `*this*` is not a node around a text but a text with a property.

## Where something stands

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#source-map
val bench   = Workbench("")
val source  = "# Title\n\nSome *words*.\n"
val decoded = MarkdownCodec.decode(
  source, bench.resolved.schema, bench.markdownRules, bench.generator, rootId = NodeId("document")
).toOption.get
// the node of this place in the source
val node    = decoded.sourceMap.nodeAt(source.indexOf("words")).get
val span    = decoded.sourceMap.spanOf(node).get
assertEquals(source.substring(span.start, span.end), "words")
```

With it a preview can scroll to where the caret is in the source, and a message can point at a line.

Whoever only wants to know how a text is built needs no document:

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#syntax
val source   = "# One\n\nText\n\n## Two\n"
val parsed   = Markdown.parseSyntax(source, MarkdownProfile.blocksOnly).toOption.get
val headings = parsed.document.children.collect {
  case MarkdownBlock.Heading(_, span, _, _, _) => source.substring(span.start, span.end).trim
}
assertEquals(headings, Vector("# One", "## Two"))
```

<!-- pages: written by docsSync -->

---

[← Nodes of your own](custom-nodes.md) · [Contents](../../../SUMMARY.md) · [JSON →](json.md)
