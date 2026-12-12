package guides.ember.demo

// #imports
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
// #imports

// #feature
/** What a node type of the application brings: its rules, and how it looks in every format. */
final case class Feature(
    extensions: Vector[Extension] = Vector.empty,
    html: HtmlSupport = HtmlSupport.empty,
    views: ViewSupport = ViewSupport.empty,
    json: JsonSupport = JsonSupport.empty,
    markdown: MarkdownSupport = MarkdownSupport.empty,
    // in copied plain text
    plain: PartialFunction[EditorNode, String] = PartialFunction.empty
)
// #feature

/** One document with everything the editor offers: the extensions, the formats and the session. No DOM is involved, so
  * the same object serves a test, the server and the browser.
  */
final class Workbench(source: String, name: String = "doc", feature: Feature = Feature()):

  // #extensions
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
  // #extensions

  // #gate
  /** Knows whether an input method, a Japanese or an accent keyboard say, is composing a word. */
  val compositions = CompositionHolder()

  /** Refuses any other change of the text while it does. */
  private object CompositionGate extends Extension:
    val id                  = ExtensionId("guides.ember.composition-gate")
    override def contribute = ExtensionContributions(
      preCommitRules = Vector(BrowserInputController.busyRule(compositions))
    )
  // #gate

  // #resolve
  val resolved: ResolvedExtensions =
    ExtensionResolver.resolve(extensions ++ feature.extensions :+ CompositionGate) match
      case Right(value) => value
      case Left(errors) => sys.error(errors.map(_.render).mkString("; "))
  // #resolve

  // #formats
  val html          = TableSupport.everything ++ feature.html   // how each node looks as HTML
  val semantic      = ViewSupport.semantic(html)                // the same as components
  // the editor's: a node may have a component of its own
  val views         = feature.views ++ semantic
  val codecs        = StandardJsonSupport.everything(links, media) ++ TableSupport.json ++ feature.json
  val markdownRules =
    feature.markdown ++ MarkdownSupports.everything(links, media) ++ TableSupport.markdownRules
  // #formats

  // #clipboard
  val clipboard = ClipboardCodec(
    profile = "guides/1",  // fragments of another application's profile are not read as ours
    schema = resolved.schema,
    json = codecs,
    html = html,
    htmlImport = StandardHtmlImport.everything(links, media).withRules(TableSupport.htmlImport*),
    atomText = feature.plain.applyOrElse(_, _ => "\uFFFC")
  )
  // #clipboard

  // #document
  private def read(markdown: String): Document =
    if markdown.isBlank then
      RichText.emptyDocument(resolved.schema, generator) match
        // a paragraph with an empty text: a place for the caret
        case Right(document)  => document
        case Left(violations) => sys.error(violations.map(_.render).mkString("; "))
    else
      MarkdownCodec.decode(markdown, resolved.schema, markdownRules, generator, NodeId("document"),
        MarkdownProfile.commonMarkSafeWithTables) match
        case Right(decoded) => decoded.document
        case Left(error)    => sys.error(error.render)
  // #document

  // #session
  val session: EditorSession =
    EditorSession.create(read(source), resolved, resolved.sessionConfig()) match
      case Right(value) => value
      case Left(errors) => sys.error(errors.map(_.render).mkString("; "))

  session.update(_.setSelection(RichText.caretAtStart(session.document)))
  // #session

  // #as-markdown
  def markdown: String =
    MarkdownCodec.encode(session.document, markdownRules, LossPolicy.AllowLossy).fold(_.render, _.source)
  // #as-markdown

  // #as-json
  def json: String =
    DocumentJson.encode(session.document, codecs) match
      case Right(value) => JsonText.renderPretty(value)
      case Left(errors) => errors.map(_.render).mkString("\n")
  // #as-json

  // #as-html
  def content: String =
    DocumentView.renderToHtml(session.document, semantic, RenderProfile.Content)
  // #as-html

  // #as-tree
  def tree: String =
    val document = session.document
    document.subtreeOf(document.rootId).map { id =>
      val node  = document.node(id).get
      val kind  = document.typeOf(id).fold("?")(_.typeId.value)
      val words = node match
        case text: TextNode => text.marks.markIds.map(_.value).mkString(s" \"${text.text}\" ", " ", "")
        case _              => ""
      s"${"  " * document.ancestorsOf(id).size}$kind  ${id.value}$words"
    }.mkString("\n")
  // #as-tree

  // #select
  /** Selects the first text that has these words, as a reader does with the mouse. */
  def select(words: String): Unit =
    position(words).foreach { (text, start) =>
      session.update(_.select(RangeSelection(
        Point.textAfter(text.id, start),
        Point.textBefore(text.id, start + words.length)
      )))
    }

  /** Sets the caret behind the first text that has these words. */
  def caretAfter(words: String): Unit =
    position(words).foreach { (text, start) =>
      session.update(_.select(RangeSelection.caret(Point.textAfter(text.id, start + words.length))))
    }

  private def position(words: String): Option[(TextNode, Int)] =
    session.document.inDocumentOrder.collectFirst {
      case text: TextNode if text.text.contains(words) => text -> text.text.indexOf(words)
    }
  // #select

  // #reset
  /** The document as it was at first. An import: the history starts again with it. */
  def reset(): Either[UpdateError, Commit] =
    session.update(TransactionMeta(origin = Origin.Import)) { tx =>
      val document = read(source)
      tx.restore(document, RichText.caretAtStart(document))
    }
  // #reset

  def words: Int =
    session.document.inDocumentOrder.collect { case text: TextNode => text.text }.mkString(" ")
      .split("\\s+").count(_.nonEmpty)
