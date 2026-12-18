# HTML

HTML comes out of a document for a page, a mail or a copy, and into one from a paste or an old text. Both ways go through the types of node, so
nothing can pass that has none.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/html "component: ember/html")

Write anything into the field: a `style`, an `iframe`, a list without its end tags. The lines with an exclamation mark say what was left out.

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

```scala src=guides/ember/src/main/scala/guides/ember/demo/Formats.scala#html
final class HtmlReader extends Reader("HTML from somewhere else",
      "<h2 onclick=\"steal()\">A page</h2>\nloose text <b>in bold</b>\n" +
        "<marquee>moving</marquee>\n<script>steal()</script>\n<ul><li>one<li>two</ul>"):
  private val bench = Workbench("")
  private val rules =
    StandardHtmlImport.everything(bench.links, bench.media).withRules(TableSupport.htmlImport*)

  protected def read(source: String): String =
    val root = NodeId("document")
    HtmlImport.imported(source, bench.resolved.schema, rules, bench.generator, root) match
      case Left(error)     => error.render
      case Right(imported) =>
        val clean = DocumentView.renderToHtml(imported.document, bench.views, RenderProfile.Content)
        val lost  = imported.diagnostics.map(loss => s"! ${loss.render}")
        (clean.replaceAll("<!--ui:[^>]*-->", "") +: lost).mkString("\n")
```

## Out of a document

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

```scala src=guides/ember/src/main/scala/guides/ember/demo/Workbench.scala#as-html
def content: String =
  DocumentView.renderToHtml(session.document, semantic, RenderProfile.Content)
```

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#html
val bench = Workbench("# Title\n\nSome **words**.\n")
val html  = bench.content.replaceAll("<!--.*?-->", "")  // the marks of the server rendering
assertEquals(html, "<article><h1><span>Title</span></h1>" +
  "<p><span>Some </span><span><strong>words</strong></span><span>.</span></p></article>")
```

The elements say what is meant: `strong` and `em`, `blockquote`, `th` with its alignment, `img` always with an `alt`. Every text has a `span` of its
own, which is how the editor later finds it again. The comments that the test removes are the marks by which the browser
[takes over the page](rendering.md).

One description serves the page and the editor. `HtmlSemantics` says for a node which element it is, and `RenderProfile` for whom:

| | |
|---|---|
| `RenderProfile.Content` | for readers: nothing of the editor is in it |
| `RenderProfile.Editor` | with `data-ember-node`, the id of the node |

Attributes are not free text:

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#attributes
assert(HtmlAttribute.parse("href", "/people").isDefined)
// no such attribute can be written
assert(HtmlAttribute.parse("onclick", "steal()").isEmpty)
assert(HtmlAttribute.parse("style", "position: fixed").isEmpty)
```

## From HTML

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#html-import
val bench = Workbench("")
val page  = """<h2 onclick="steal()">News</h2>Loose <b>text</b><script>steal()</script>
              |<a href="javascript:steal()">More</a> <blink>now</blink>""".stripMargin
val rules = StandardHtmlImport.everything(bench.links, bench.media)
val read  = HtmlImport.imported(
  page, bench.resolved.schema, rules, bench.generator, rootId = NodeId("document")
).toOption.get

val markdown = MarkdownCodec.encode(read.document, bench.markdownRules).map(_.source)
assertEquals(markdown, Right("## News\n\nLoose **text** More now\n"))
assertEquals(read.diagnostics.map(_.kind).toSet, Set(
  HtmlLoss.DroppedAttribute, HtmlLoss.DroppedElement, HtmlLoss.RefusedUrl, HtmlLoss.UnwrappedElement
))
```

| What was found | What becomes of it | `HtmlLoss` |
|---|---|---|
| `script`, `style`, `iframe`, `svg`, a form | left out, with its content | `DroppedElement` |
| an element nobody knows | its content stays | `UnwrappedElement` |
| an event handler, an unknown attribute | left out | `DroppedAttribute` |
| a `style` | a closed list of properties is read for rules that want it, the others are left out | `DroppedAttribute` for those |
| an address the policy refuses | the words stay, the link goes | `RefusedUrl` |
| too long, too deep | no document | `LimitExceeded` |

This is not a filter that looks for bad things in HTML. It builds a document, and a document has no place for a script. Text that stands
around without a paragraph gets one, a `b` becomes `Strong`, and a list without end tags is a list.

`StandardHtmlImport.everything(links, media)` reads the standard types, `withRules(TableSupport.htmlImport*)` adds the tables, and an
`HtmlImportRule` of your own reads what your pages call something else. The parser works on a server too: it is made for fragments, not for
whole pages, and needs no browser.

<!-- pages: written by docsSync -->

---

[← JSON](json.md) · [Contents](../../../SUMMARY.md) · [Server and browser →](rendering.md)
