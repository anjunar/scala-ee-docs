package guides.ember.demo

// #imports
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
// #imports

// #node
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
// #node

// #extension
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
// #extension

// #html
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
// #html

// #view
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
// #view

// #json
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
// #json

// #markdown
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
// #markdown

// #feature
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
// #feature
