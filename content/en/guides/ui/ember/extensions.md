# Extensions

The core knows a root, texts and the rules of a tree. Everything else comes from extensions: paragraphs, lists, undo, and what
an application adds.

<details><summary>Imports</summary>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Workbench.scala#imports
import ember.editor.browser.{BrowserInputController, CompositionHolder}
import ember.editor.clipboard.{ClipboardCodec, ClipboardExtension}
import ember.editor.code.CodeExtension
import ember.editor.core.*
import ember.editor.history.{History, HistoryConfig}
import ember.editor.html.{HtmlSupport, RenderProfile}
import ember.editor.image.{ImageExtension, MediaUrlPolicy}
import ember.editor.json.{DocumentJson, JsonSupport, JsonText}
import ember.editor.link.{LinkExtension, LinkUrlPolicy}
import ember.editor.list.ListExtension
import ember.editor.markdown.{LossPolicy, MarkdownCodec, MarkdownProfile, MarkdownSupport}
import ember.editor.richtext.RichText
import ember.editor.standard.{MarkdownSupports, StandardHtmlImport, StandardJsonSupport, TableSupport}
import ember.editor.table.TableExtension
import ember.editor.ui.{DocumentView, ViewSupport}
```

</details>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Workbench.scala#extensions
// the ids of new nodes: doc1, doc2, …
val generator = NodeIdGenerator.sequential(name)
val links     = LinkUrlPolicy.default   // which link targets are allowed
val media     = MediaUrlPolicy.default  // which image addresses are allowed
// undo and redo, for this one session
val history   = History(HistoryConfig.default)

private val extensions = Vector(
  RichText(generator),                  // paragraphs, headings, quotes, marks
  ListExtension(generator),
  LinkExtension(generator, links),
  CodeExtension(generator),
  ImageExtension(generator, media),
  TableExtension(generator),
  ClipboardExtension(generator),        // copy, cut and paste of parts of a document
  history
)
```

```scala src=guides/ember/src/main/scala/guides/ember/demo/Workbench.scala#resolve
val resolved: ResolvedExtensions =
  ExtensionResolver.resolve(extensions ++ feature.extensions :+ CompositionGate) match
    case Right(value) => value
    case Left(errors) => sys.error(errors.map(_.render).mkString("; "))
```

`ExtensionResolver` puts them into an order and checks them as a whole, before there is a session. It finds an extension given
twice, one that needs another which is missing, extensions that need each other in a circle, two node types of the same name,
and two replacements for one type.

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#resolve-errors
val generator = NodeIdGenerator.sequential()
val twice     = ExtensionResolver.resolve(Vector(RichText(generator), RichText(generator)))
assertEquals(twice.left.map(_.map(_.getClass.getSimpleName)), Left(Vector("DuplicateExtension")))

object Needy extends Extension:
  val id                 = ExtensionId("guides.needy")
  override def dependsOn = Vector(ExtensionId("guides.word-limit"))
val missing = ExtensionResolver.resolve(Vector(RichText(generator), Needy))
assertEquals(missing.left.map(_.head.getClass.getSimpleName), Left("MissingDependency"))
```

The order in the list matters only between equals: whoever depends on another comes after it in any case.

```scala src=guides/ember/src/main/scala/guides/ember/demo/Workbench.scala#session
val session: EditorSession =
  EditorSession.create(read(source), resolved, resolved.sessionConfig()) match
    case Right(value) => value
    case Left(errors) => sys.error(errors.map(_.render).mkString("; "))

session.update(_.setSelection(RichText.caretAtStart(session.document)))
```

A session belongs to its extensions for good. A `History` remembers the steps of one session, so every session gets a new one.

## What an extension contributes

| Field of `ExtensionContributions` | What it adds |
|---|---|
| `nodeTypes` | kinds of node, for the schema ([Nodes of your own](custom-nodes.md)) |
| `replacements` | a special kind in place of a built-in one, for new nodes |
| `commands` | handlers for [commands](session.md#commands), with a priority |
| `preCommitRules` | conditions without which there is no commit |
| `transforms` | repairs that run before every commit |
| `fields` | values the session keeps beside the document |
| `selectionMappers` | kinds of [selection](selection.md), like the cells of a table |

`dependsOn` names the extensions it needs. `install(session)` runs once when the session starts, and what it returns is closed
with the session: the place for a listener or a timer.

The next three sections each write one. Together they run like this:

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#extending
val ours  = Vector(WordLimit(5), Dashes, EditCounter)
val bench = Workbench("One two three\n", feature = Feature(extensions = ours))
bench.caretAfter("three")

bench.session.dispatch(RichText.InsertText, " -- four")  // the dash counts as a word here
assertEquals(bench.markdown, "One two three – four\n")

val over = bench.session.dispatch(RichText.InsertText, " five")
assert(over.left.exists(_.message.contains("6 words, and 5 are allowed.")))
assertEquals(bench.markdown, "One two three – four\n")
assertEquals(bench.session.state.fields(Edits), 1)
```

## A rule

```scala src=guides/ember/src/main/scala/guides/ember/demo/Extending.scala#limit
final case class TooManyWords(words: Int, limit: Int) extends EditorError:
  def message                       = s"$words words, and $limit are allowed."
  override def path: DiagnosticPath = DiagnosticPath.Root

/** Refuses the commit that would go over the limit: the document stays as it was. */
final class WordLimit(limit: Int) extends Extension:
  val id = ExtensionId("guides.word-limit")

  override def contribute = ExtensionContributions(
    preCommitRules = Vector(PreCommitRule("guides.word-limit") { candidate =>
      val words = WordLimit.count(candidate.document)
      Option.when(candidate.documentChanged && words > limit)(TooManyWords(words, limit))
    })
  )

object WordLimit:
  def count(document: DocumentRead): Int =
    document.nodes.collect { case text: TextNode => text.text.split("\\s+").count(_.nonEmpty) }.sum
```

A rule sees the finished candidate, after all repairs, and answers with an error or with nothing. If it objects, the document
stays as it was, whoever wanted the change: a key, a paste, a button, a call from outside. To disable a button would only
have stopped the button.

## A transform

```scala src=guides/ember/src/main/scala/guides/ember/demo/Extending.scala#transform
/** Two hyphens become a dash, in whatever way they came into the text. */
object Dashes extends Extension:
  val id = ExtensionId("guides.dashes")

  override def contribute = ExtensionContributions(transforms = Vector(Replace))

  private object Replace extends Transform[TextNode]:
    val name     = "guides.dashes"
    val nodeType = TextNode

    def transform(node: TextNode, scope: TransformScope): Unit =
      val at = node.text.indexOf("--")
      if at >= 0 && !node.marks.contains(StandardMarks.InlineCode.markId) then
        // runs again until no transform changes anything
        scope.spliceText(node.id, at, 2, "–")
```

A transform is registered for a kind of node and is called for every such node the transaction has touched. It changes the
document through the `TransformScope`, and what it changes is looked at again, until no transform has anything left to do. That
is how two lists that meet become one, and how every cell of a table gets its paragraph.

Three phases order them: `Early` for repairs others build on, `Normalize` for most, `Late` for additions to a finished tree.
Two transforms that undo each other's work would never end. The session stops them after 32 rounds, names them, and refuses
the commit.

## A field

```scala src=guides/ember/src/main/scala/guides/ember/demo/Extending.scala#field
/** A value the session keeps beside the document: how many changes the user has made. */
object Edits extends StateField[Int]:
  val name    = "guides.edits"
  val initial = 0

  override def reduce(current: Int, candidate: CommitCandidate): Either[EditorError, Int] =
    val counts = candidate.documentChanged && candidate.meta.origin == Origin.User
    Right(if counts then current + 1 else current)

object EditCounter extends Extension:
  val id                  = ExtensionId("guides.edit-counter")
  override def contribute = ExtensionContributions(fields = Vector(Edits))
```

A field has a value in every state, and `reduce` computes the next one at each commit. It may also refuse, then there is no
commit. `onDocumentChange` says whether a value survives a change of the text, `onHistoryRestore` whether undo brings back
the old one. `session.state.fields(Edits)` reads it.

## What the modules contribute

| Extension | Module | What it brings |
|---|---|---|
| `RichText(generator)` | `-rich-text` | paragraph, heading, quote, breaks, marks: [Text and blocks](rich-text.md) |
| `ListExtension(generator)` | `-list` | [Lists](lists.md) |
| `LinkExtension(generator, policy)` | `-link` | [Links](links.md) |
| `CodeExtension(generator)` | `-code` | [Code](code.md) |
| `ImageExtension(generator, policy)` | `-image` | [Images](images.md) |
| `TableExtension(generator)` | `-table` | [Tables](tables.md) |
| `ClipboardExtension(generator)` | `-clipboard` | inserting parts of a document: [The clipboard](clipboard.md) |
| `History(config)` | `-history` | [Undo and redo](history.md) |
| `FormFieldExtension(field)` | `-forms` | the value of a form field, kept up to date with each commit |

They take the same `NodeIdGenerator`, because ids must not meet. `sequential("doc")` counts, which makes a test or a page of
the server repeatable.

## A gate for compositions

An input method builds a word in several steps, and while it does, the text under it belongs to the browser. A change from
elsewhere in that moment, an upload that arrives or a timer, would break the word. This rule holds it off:

```scala src=guides/ember/src/main/scala/guides/ember/demo/Workbench.scala#gate
/** Knows whether an input method, a Japanese or an accent keyboard say, is composing a word. */
val compositions = CompositionHolder()

/** Refuses any other change of the text while it does. */
private object CompositionGate extends Extension:
  val id                  = ExtensionId("guides.ember.composition-gate")
  override def contribute = ExtensionContributions(
    preCommitRules = Vector(BrowserInputController.busyRule(compositions))
  )
```

The [control](control.md) has it built in. In an editor of your own it belongs on the list.

<!-- pages: written by docsSync -->

---

[← The session](session.md) · [Contents](../../../SUMMARY.md) · [Text and blocks →](rich-text.md)
