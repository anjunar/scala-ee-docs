# Nodes of your own

A mention of a person, a formula, a chart: what an application needs in its texts becomes a type of node, with the same rights as a
paragraph. This page builds the mention.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/custom-nodes "component: ember/mention")

Press "Mention Ada Lovelace". In the document it is one character: the arrow keys step over it, Backspace deletes it as a whole, and
the tabs below show what it looks like in every format.

<details><summary>Imports</summary>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Mention.scala#imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.setAttribute
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.TextComponent.text
import ember.editor.core.*
import ember.editor.html.{HtmlAttribute, HtmlSemantics, HtmlShape, HtmlSupport, RenderProfile}
import ember.editor.json.*
import ember.editor.markdown.*
import ember.editor.toolbar.ToolbarGroup
import ember.editor.ui.{NodeView, ViewSupport}
```

</details>

## The node

```scala src=guides/ember/src/main/scala/guides/ember/demo/Mention.scala#node
/** A person named in the text. An atom: it has no children and no place for the caret inside. */
final case class MentionNode(id: NodeId, person: String, name: String) extends AtomNode

object MentionNode extends NodeType[MentionNode]:
  // what stored documents call it: it never changes
  val typeId = NodeTypeId("guides.mention/1")

  def project(node: EditorNode): Option[MentionNode] = node match
    case mention: MentionNode => Some(mention)
    case _                    => None

  def rekey(node: MentionNode, id: NodeId): MentionNode = node.copy(id = id)

  override def validate(node: MentionNode, document: DocumentRead): Vector[Violation] =
    if node.name.nonEmpty then Vector.empty
    else Vector(Violation.reject(node, "A mention needs a name.", document))
```

A node is a class with an id and a companion that describes it. `typeId` is what stored documents call it, so it stays what it is once
the first text is saved; the number after the slash is for the day when it has to change. `validate` runs with every document and every
commit that touches a mention.

A node with content extends `ElementNode` instead of `AtomNode`, has `children`, and its companion is an `ElementNodeType` with a
`withChildren`. The caret goes inside, and everything that works in a paragraph works in it too.

## The command

```scala src=guides/ember/src/main/scala/guides/ember/demo/Mention.scala#extension
final case class Person(key: String, name: String)

/** What the editor can do with it: one command, which puts a mention where the caret is. */
final class MentionExtension(generator: NodeIdGenerator) extends Extension:
  val id = ExtensionId("guides.mention")

  override def contribute = ExtensionContributions(
    nodeTypes = Vector(MentionNode),
    commands = Vector(CommandRegistration(MentionExtension.Mention)(insert))
  )

  private def insert(scope: TransformScope, person: Person): CommandResult = scope.selection match
    case Some(range @ RangeSelection(_, Point.Text(run, offset, _))) if range.isCollapsed =>
      val document = scope.document
      val block    = document.parentOf(run).get
      val length   = document.node(run).collect { case text: TextNode => text.text.length }.get
      val rest     = generator.nextFor(document)
      if offset == length then
        scope.insert(block, document.indexOfChild(run).get + 1, TextNode(rest, "", MarkSet.empty))
      else scope.splitText(run, offset, rest)  // the text goes on behind it
      val mention = MentionNode(generator.nextFor(scope.document), person.key, person.name)
      scope.insert(block, scope.document.indexOfChild(run).get + 1, mention)
      scope.select(RangeSelection.caret(Point.textAfter(rest, 0)))
      CommandResult.Handled
    case _ => CommandResult.Pass               // not for us: nothing was changed

object MentionExtension:
  val Mention: EditorCommand[Person] = EditorCommand.of[Person]("guides.mention")
```

The handler changes the document through the `scope`. It only does what is its own: it splits the text at the caret and puts the mention
between the halves. That the halves become one text again when the mention is deleted is the business of the rich text. `Pass` says that
the situation is not one for this handler, with a whole word selected for instance.

## How it looks as HTML

```scala src=guides/ember/src/main/scala/guides/ember/demo/Mention.scala#html
/** One description for the stored HTML, the server's page and the editor. */
object MentionHtml extends HtmlSemantics[MentionNode]:
  val nodeType = MentionNode

  def shapeOf(node: MentionNode, profile: RenderProfile): HtmlShape = profile match
    case RenderProfile.Content =>
      val address = HtmlAttribute("href", s"/people/${node.person}")
      HtmlShape.TextRun("a", s"@${node.name}", Vector(address))
    case RenderProfile.Editor =>
      HtmlShape.TextRun("span", s"@${node.name}", Vector(
        // how the editor finds the node of an element
        HtmlAttribute.editor("node", node.id.value),
        HtmlAttribute("class", "demo-mention")
      ))
```

`RenderProfile.Content` is the page a reader gets and what is copied for other programs. `RenderProfile.Editor` is the view in the editor,
where `data-ember-node` carries the id. `HtmlAttribute` takes only a few names, `href`, `src`, `alt`, `title`, `class` and the like. A
`style` or an `onclick` is an error, and not only for a reader's input but for your code as well.

That is enough to show the node. It gets a component of its own only if the editor has to do something a description cannot:

```scala src=guides/ember/src/main/scala/guides/ember/demo/Mention.scala#view
/** What stands in the editor: a component like any other. Without one the description above would do. */
final class MentionElement(node: MentionNode) extends ElementComponent:
  val tagName = "span"
  val name    = Property(node.name)

  override def compose(): Unit =
    render(this) {
      classes = "demo-mention"
      setAttribute("data-ember-node", node.id.value)
      setAttribute("contenteditable", "false")  // for the browser it is one character
      text(name.map(value => s"@$value")) {}
    }

object MentionView extends NodeView[MentionNode]:
  val nodeType = MentionNode

  def create(node: MentionNode, profile: RenderProfile) = MentionElement(node)

  def accepts(component: AbstractComponent, node: MentionNode, profile: RenderProfile) =
    component.isInstanceOf[MentionElement]

  def update(component: AbstractComponent, node: MentionNode, profile: RenderProfile) = component match
    // only called when the node changed
    case element: MentionElement => element.name.set(node.name)
    case _                       => ()
```

`create` makes the component, `update` gets it to a new state when the node has changed, and `accepts` says whether it still can. It is a
[component](../components.md) like any other, with properties, events and an end. A chart in a text is built the same way.

## JSON and Markdown

```scala src=guides/ember/src/main/scala/guides/ember/demo/Mention.scala#json
/** Only its own fields: the id, the type and the version are written for every node alike. */
object MentionJson extends NodeJsonCodec[MentionNode]:
  val nodeType = MentionNode

  def encode(node: MentionNode, context: EncodeContext) =
    Right(Vector("person" -> JsonValue.Str(node.person), "name" -> JsonValue.Str(node.name)))

  def decode(id: NodeId, payload: JsonValue.Obj, context: DecodeContext) =
    for
      person <- payload.string("person", context.path)
      name   <- payload.string("name", context.path)
    yield MentionNode(id, person, name)
```

```scala src=guides/ember/src/main/scala/guides/ember/demo/Mention.scala#markdown
/** In Markdown a mention is a link to `person:`; any other link is left to the rule for links. */
object MentionMarkdown extends MarkdownInlineRule:
  val id = "guides.mention"

  def decode(inline: MarkdownInline, marks: MarkSet, children: Vector[NodeId], sink: NodeSink) =
    inline match
      case MarkdownInline.Link(_, span, s"person:$person", _, label) =>
        val name = MarkdownInline.plainText(label).stripPrefix("@")
        sink.discard(children)  // the label was read as text already
        Some(Vector(sink.add(span)(MentionNode(_, person, name))))
      case _ => None

  def handles(node: EditorNode) = node.isInstanceOf[MentionNode]

  def encode(node: EditorNode, children: Vector[MarkdownInline], sink: SyntaxSink) = node match
    case MentionNode(_, person, name) =>
      val label  = MarkdownInline.Text(sink.fresh(), sink.nowhere, s"@$name")
      val target = s"person:$person"
      Some(Vector(MarkdownInline.Link(sink.fresh(), sink.nowhere, target, None, Vector(label))))
    case _ => None
```

Markdown has no mentions, so the rule takes a form Markdown does have: a link with a scheme of its own. Another program shows the name as a
link, and this one reads the mention back. The rule stands before the one for links, because the first rule that answers decides.

## Putting it together

```scala src=guides/ember/src/main/scala/guides/ember/demo/Mention.scala#feature
object Mentions:
  val people = Vector(Person("ada", "Ada Lovelace"), Person("grace", "Grace Hopper"))

  /** An editor with mentions: what the node brings, in one value. */
  def workbench(markdown: String): Workbench =
    val generator = NodeIdGenerator.sequential("person")
    Workbench(markdown, feature = Feature(
      extensions = Vector(MentionExtension(generator)),
      html = HtmlSupport.of(MentionHtml),
      views = ViewSupport.of(MentionView),
      json = JsonSupport.of(MentionJson),
      markdown = MarkdownSupport.of(MentionMarkdown),
      plain = { case MentionNode(_, _, name) => s"@$name" }
    ))

  /** A button for each person. */
  def tools(offered: Tools): Vector[ToolbarGroup] =
    val mention = MentionExtension.Mention
    val buttons = people.map { person =>
      val label = s"Mention ${person.name}"
      offered.command(person.key, label, "alternate_email", mention, person)(offered.ready)
    }
    Vector(offered.history, ToolbarGroup("People", buttons))
```

`Feature` is nothing of Ember, only a class of these examples that holds the five parts. The [workbench](extensions.md) adds them to its
own. A test without a browser then says all of it in a few lines:

```scala src=guides/ember/src/test/scala/guides/ember/MentionSuite.scala#mention
val bench = Mentions.workbench("Ask [@Ada Lovelace](person:ada) about it.\n")
assert(bench.content.contains("""<a href="/people/ada">@Ada Lovelace</a>"""))
assert(bench.json.contains(""""type": "guides.mention/1""""))

bench.caretAfter("about it.")
bench.session.dispatch(RichText.InsertText, " Or ")
bench.session.dispatch(MentionExtension.Mention, Person("grace", "Grace Hopper"))
bench.session.dispatch(RichText.InsertText, "!")
assertEquals(
  bench.markdown,
  "Ask [@Ada Lovelace](person:ada) about it. Or [@Grace Hopper](person:grace)!\n"
)
```

<!-- pages: written by docsSync -->

---

[← The clipboard](clipboard.md) · [Contents](../../../SUMMARY.md) · [Markdown →](markdown.md)
