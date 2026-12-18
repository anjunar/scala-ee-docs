# Code

A code block holds one text, as it is: no marks, no repairs, every space and every empty line.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/code "component: ember/code")

Enter makes a new line in the same block. Enter in an empty last line leaves it. The language button asks for the language and
for whatever else stands behind it in Markdown.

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

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#code
val bench = Workbench("val x = 1\n")
bench.session.dispatch(CodeCommands.ToggleCodeBlock, CodeInfo.of("scala"))
bench.caretAfter("val x = 1")
bench.session.dispatch(RichText.InsertParagraph)  // Enter: a new line of the same block
bench.session.dispatch(RichText.InsertText, "println(x)")
bench.session.dispatch(CodeCommands.IndentLine)
assertEquals(bench.markdown, "```scala\nval x = 1\n  println(x)\n```\n")

bench.session.dispatch(CodeCommands.SetCodeInfo, CodeInfo.parse("scala {highlight=2}"))
bench.session.dispatch(CodeCommands.OutdentLine)
assertEquals(bench.markdown, "```scala {highlight=2}\nval x = 1\nprintln(x)\n```\n")
```

| Command | Payload |
|---|---|
| `CodeCommands.ToggleCodeBlock` | `CodeInfo.of("scala")` or `CodeInfo.empty`; makes a block and dissolves it |
| `CodeCommands.SetCodeInfo` | the new language and the rest |
| `CodeCommands.IndentLine`, `OutdentLine` | none; two spaces, never a tab |

Dissolved, every line becomes a paragraph, because a line break in a paragraph is only a space to HTML:

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#code-back
bench.session.dispatch(CodeCommands.ToggleCodeBlock, CodeInfo.empty)
assertEquals(bench.markdown, "val x = 1\n\nprintln(x)\n")  // one line, one paragraph
```

## The language

Markdown writes a line behind the fence, for instance `scala {highlight=2}`. `CodeInfo` keeps its first word as `language` and the
rest as `meta`, and writes both back unchanged. In HTML the language is the class `language-scala`. A word that cannot be a
language stays in `meta` and is not lost.

## Colours

The document knows nothing of colours. `CodeDecorations.attach(session, view)` from `scala-ee-ui-ember-code-highlighting` colours the
text that stands there, with the browser's [CSS Custom Highlight API](https://developer.mozilla.org/en-US/docs/Web/API/CSS_Custom_Highlight_API):
no elements around the words, nothing that could disturb the caret. The [control](control.md) does it by itself, and the example
above too. The page says which colour a kind of word has:

```css
::highlight(ember-tok-keyword) { color: #a0461d; }
```

The kinds are `keyword`, `type`, `string`, `escape`, `number`, `comment`, `operator`, `punctuation`, `function`, `variable`,
`constant`, `tag`, `attribute`, `property`, `meta`, `heading`, `emphasis`, `strong`, `link` and `code`. There are grammars for Scala,
JavaScript and TypeScript, JSON, HTML and XML, CSS, shell and Markdown.

Where there is no live editor, in a page of the server or a mail, `StaticHighlight.html(code, Some("scala"))` writes the same
kinds as classes, `ember-tok-keyword` and so on.

<!-- pages: written by docsSync -->

---

[← Links](links.md) · [Contents](../../../SUMMARY.md) · [Images and uploads →](images.md)
