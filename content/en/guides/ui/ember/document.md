# The document

A document is a value: an immutable tree of nodes that is valid, or does not exist. The editor in the page, the server and the
tests all work with the same one.

<details><summary>Imports</summary>

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#imports
import ember.editor.core.*
import ember.editor.history.HistoryCommands
import ember.editor.list.{ListCommands, ListKind}
import ember.editor.richtext.*
import guides.ember.demo.*
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/document "component: ember/document")

The tabs below the editor show one document in four ways. The first is the tree: each line is a node, with its type and its
id. Make a word bold and look at the tree again. The text has become three nodes, because a *mark* belongs to a whole
`TextNode`.

## Nodes and ids

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#build
val text      = TextNode(NodeId("t"), "Hello", MarkSet.of(StandardMarks.Strong))
// children are named by their ids
val paragraph = ParagraphNode(NodeId("p"), Vector(text.id))
val root      = RootNode(NodeId("root"), Vector(paragraph.id))

val document = Document.build(schema, root.id, Vector(root, paragraph, text)).toOption.get
assertEquals(document.childrenOf(root.id), Vector(paragraph.id))
assertEquals(document.parentOf(text.id), Some(paragraph.id))
assertEquals(document.inDocumentOrder.map(_.id.value).toList, List("root", "p", "t"))
```

A node holds the ids of its children, not the children themselves. That is why changing a word in a long text makes one new
`TextNode` and a new index, and nothing else: no parent has to be rebuilt. An id stays with its node as long as the node
exists, also when it moves. The view, the selection and the undo history rely on that.

There are three kinds of node:

| Kind | Examples |
|---|---|
| `ElementNode`, with children | `RootNode`, `ParagraphNode`, `HeadingNode`, `ListItemNode`, `LinkNode` |
| `TextNode`, with a text and marks | the only one that holds characters |
| `AtomNode`, neither | `ImageNode`, `BreakNode`, a [mention](custom-nodes.md) |

## Valid, or none

`Document.build` is the only way to a document. It checks five things, one after the other, and stops at the first that fails:
no id twice, no child that does not exist, no node below itself, none that nobody points to, and at last what the node types
themselves demand, a heading with nothing but inline content for example.

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#violation
val ghost    = ParagraphNode(NodeId("p"), Vector(NodeId("ghost")))
val problems = Document.build(schema, root.id, Vector(root, ghost)).swap.toOption.get
assertEquals(problems.map(_.getClass.getSimpleName), Vector("MissingChild"))
assertEquals(problems.head.path.render, "<root>#p.children[0]")
```

The result is an `Either`, with every violation of the stage and the path to it. So whoever has a `Document` in hand has
nothing left to check.

## Operations

Seven operations change a document, and everything else is made of them:

| Operation | What it does |
|---|---|
| `Insert`, `Remove`, `Move` | a node with everything below it |
| `Replace` | another node under the same id |
| `SpliceText` | takes characters out of a text and puts others in |
| `SplitText`, `MergeText` | one text into two, two into one |

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#operations
val exclaim = Operation.SpliceText(text.id, start = 5, deleteCount = 0, inserted = "!")
val result  = document.applyOperation(exclaim).toOption.get
assertEquals(textOf(result.document), "Hello!")
assertEquals(textOf(document), "Hello")                    // the first one is as it was
assertEquals(result.changes.changedNodes, Set(text.id))

val end = result.mapping.map(Point.textAfter(text.id, 5))  // where is this place now?
assertEquals(end, MappedPoint.Preserved(Point.textAfter(text.id, 6)))
```

An operation answers with three things: the new document, the set of nodes it changed, and a mapping that says where each
place of the old document is in the new one. `MappedPoint.Preserved` means that the place still exists; `Displaced` is the
nearest one after its own was deleted.

`applyAll` applies several, all or none:

```scala src=guides/ember/src/test/scala/guides/ember/KernelSuite.scala#atomic
val refused = document.applyAll(Seq(
  Operation.SpliceText(text.id, 0, 5, "Bye"),
  Operation.Remove(NodeId("ghost"))  // there is no such node
))
assert(refused.isLeft)               // and no document with half of it
```

An application rarely calls operations itself. It works with a [session](session.md), whose transactions are built on them.

## A document without an editor

A server that reads, checks or converts texts needs nothing but the headless modules, `scala-ee-ui-ember-core`, `-rich-text`
and the formats. They do not know a DOM and run in a plain Node.js process.

```scala src=guides/ember/src/main/scala/guides/ember/Headless.scala#session
/** An empty document, a session over it, and three commands: no DOM involved. */
def write(): Document =
  val generator = NodeIdGenerator.sequential()
  val resolved  = ExtensionResolver.resolve(Vector(RichText(generator)))
    .getOrElse(sys.error("extensions"))
  val document  = RichText.emptyDocument(resolved.schema, generator)
    .getOrElse(sys.error("document"))
  val session   = EditorSession.create(document, resolved, resolved.sessionConfig())
    .getOrElse(sys.error("session"))

  session.update(_.setSelection(RichText.caretAtStart(session.document)))
  session.dispatch(RichText.InsertText, "Hello, ")
  // what is typed next is strong
  session.dispatch(RichText.ToggleMark, StandardMarks.Strong)
  session.dispatch(RichText.InsertText, "Ember")
  session.document  // immutable: each command made a new one
```

```scala src=guides/ember/src/main/scala/guides/ember/Headless.scala#formats
def markdown(document: Document): String =
  MarkdownCodec.encode(document, MarkdownSupports.everything(), LossPolicy.Strict) match
    case Right(encoded) => encoded.source
    case Left(error)    => sys.error(error.render)  // Strict refuses to lose anything

def html(document: Document): String =
  // the server's HTML, which the browser claims
  DocumentView.renderToHtml(document, ParagraphSupport.views)
```

<!-- pages: written by docsSync -->

---

[← The editor in a form](form-field.md) · [Contents](../../../SUMMARY.md) · [The session →](session.md)
