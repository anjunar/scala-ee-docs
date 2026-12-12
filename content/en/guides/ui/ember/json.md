# JSON

JSON is the form to store a document in. It holds everything, it is versioned, and it is checked when it is read.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/json "component: ember/json")

Change something in it: a letter of a `type`, an id among the `children`, a comma. The result says what is wrong and where.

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

```scala src=guides/ember/src/main/scala/guides/ember/demo/Formats.scala#json
final class JsonReader extends Reader("A stored document", Workbench("Stored **text**.\n").json):
  private val bench = Workbench("")

  protected def read(source: String): String =
    DocumentJson.decodeString(source, bench.resolved.schema, bench.codecs) match
      // with the place in the JSON
      case Left(errors)  => errors.map(error => s"! ${error.render}").mkString("\n")
      case Right(result) =>
        DocumentView.renderToHtml(result.document, bench.views, RenderProfile.Content)
          .replaceAll("<!--ui:[^>]*-->", "")
```

## Writing and reading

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

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#json
val bench  = Workbench("# Title\n\nSome **words**.\n")
val stored = DocumentJson.encodeToString(bench.session.document, bench.codecs).toOption.get
val read   = DocumentJson.decodeString(stored, bench.resolved.schema, bench.codecs).toOption.get
// byte for byte
assertEquals(DocumentJson.encodeToString(read.document, bench.codecs), Right(stored))
```

The same document always gives the same bytes, so two versions can be compared as texts. The characters `<`, `>` and `&` are escaped, so the
JSON may stand in a `script` element of a page.

It is the document and nothing else. There is no selection in it, no undo and no revision.

## The envelope

| Field | |
|---|---|
| `format`, `formatVersion` | `ember-document`, 1 |
| `schemaVersion` | the version of your documents; you raise it |
| `root` | the id of the first node |
| `nodes` | a list: each with `id`, `type`, `codecVersion`, its own fields and its `children` |

It is a list and not an object with the ids as keys, because an object would swallow an id that appears twice.

## Reading what somebody sent

Reading goes from the outside to the inside: JSON at all, the limits, the envelope, each node with its codec, and then the rules of the
[document](document.md#valid-or-none). Every error has a path.

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#json-errors
val broken = stored.replace("\"codecVersion\":1", "\"codecVersion\":9")
val errors = DocumentJson.decodeString(broken, bench.resolved.schema, bench.codecs)
  .left.getOrElse(Vector.empty)
// written by a newer build
assert(errors.forall(_.isInstanceOf[DecodeError.UnsupportedCodecVersion]))
```

A node written by a newer version is refused. It may have a field this version does not know, and it would be gone at the next save.

`DecodeLimits` has bounds for the length, the depth, the number of nodes and the length of a text. No person's document reaches the default
values. Set your own for a server that takes texts from strangers.

## When your documents change

The first saved document fixes the names. If one has to change, a migration lifts the old documents while they are read:

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#migration
val mentions = Mentions.workbench("Ask [@Ada](person:ada).\n")
val now      = DocumentJson.encodeToString(mentions.session.document, mentions.codecs).toOption.get
// its name in version 1
val old      = now.replace("guides.mention/1", "guides.person/1")

def renamed(value: JsonValue): JsonValue = value match
  case JsonValue.Str("guides.person/1") => JsonValue.Str("guides.mention/1")
  case JsonValue.Arr(items)  => JsonValue.Arr(items.map(renamed))
  case JsonValue.Obj(fields) => JsonValue.Obj(fields.map((key, field) => key -> renamed(field)))
  case other                 => other

val config = DecodeConfig(
  schemaVersion = 2,  // what this application writes
  migrations = SchemaMigrations.unsafe(SchemaMigration(1, 2, envelope =>
    Right(JsonValue.Obj(envelope.fields.map((name, value) => name -> renamed(value))))
  ))
)
val read = DocumentJson.decodeString(old, mentions.resolved.schema, mentions.codecs, config)
assert(read.exists(_.document.nodes.exists(_.isInstanceOf[MentionNode])))
```

A migration is a function from one envelope to the next, from version 1 to 2, from 2 to 3. It works on the JSON, before there is a document,
because the old one may not be valid any more. If a step is missing, reading fails.

A type whose *fields* change needs no migration. Its codec has a version of its own and may read the older ones: `DecodeContext` says which
one it is.

## Nodes nobody knows

A document may come from an application with other types of node. By default it is refused. Whoever only wants to show it and hand it on can
keep what is foreign:

```scala src=guides/ember/src/test/scala/guides/ember/FormatSuite.scala#unknown
val stored = """{"format":"ember-document","formatVersion":1,"schemaVersion":1,"root":"r","nodes":[""" +
  """{"id":"r","type":"ember.core.root/1","codecVersion":1,"children":["p"]},""" +
  """{"id":"p","type":"other.poll/1","codecVersion":1,"question":"Tea or coffee","children":[]}]}"""

val bench  = Workbench("")             // has no polls
val strict = DocumentJson.decodeString(stored, bench.resolved.schema, bench.codecs)
assertEquals(strict.left.map(_.map(_.getClass.getSimpleName)), Left(Vector("UnknownNodeType")))

object Unsupported extends Extension:  // a place for what nobody knows
  val id                  = ExtensionId("guides.unsupported")
  override def contribute = ExtensionContributions(nodeTypes = Vector(UnsupportedNode))

val keeping = Workbench("", feature = Feature(extensions = Vector(Unsupported)))
val config  = DecodeConfig(unknownNodes = UnknownNodePolicy.Preserve)
val kept    = DocumentJson.decodeString(stored, keeping.resolved.schema, keeping.codecs, config)
val again   = kept.flatMap(read => DocumentJson.encodeToString(read.document, keeping.codecs))
assertEquals(again, Right(stored))     // and back as it was
```

`UnsupportedNode` holds the fields as they came and interprets none of them. It counts as a block. A foreign node in the middle of a line, a
mention for example, is refused in spite of `Preserve`, because a paragraph cannot hold a block.

## Which types

`StandardJsonSupport.everything(links, media)` knows the standard types, `TableSupport.json` the tables, and `JsonSupport.of(codec)` is for
[your own](custom-nodes.md#json-and-markdown). The policies are asked here as well: a stored `javascript:` address does not become a link by
having been stored.

<!-- pages: written by docsSync -->

---

[← Markdown](markdown.md) · [Contents](../../../SUMMARY.md) · [HTML →](html.md)
