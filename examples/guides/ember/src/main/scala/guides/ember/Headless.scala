package guides.ember

// #document-imports
import ember.editor.core.*
import ember.editor.markdown.{LossPolicy, MarkdownCodec}
import ember.editor.richtext.*
import ember.editor.standard.{MarkdownSupports, ParagraphSupport}
import ember.editor.ui.DocumentView
// #document-imports

object Headless:
  // #session
  /** An empty document, a session over it, and three commands: no DOM involved. */
  def write(): Document =
    val generator = NodeIdGenerator.sequential()
    val resolved  = ExtensionResolver.resolve(Vector(RichText(generator))).getOrElse(sys.error("extensions"))
    val document  = RichText.emptyDocument(resolved.schema, generator).getOrElse(sys.error("document"))
    val session   = EditorSession.create(document, resolved, resolved.sessionConfig()).getOrElse(sys.error("session"))

    session.update(_.setSelection(RichText.caretAtStart(session.document)))
    session.dispatch(RichText.InsertText, "Hello, ")
    session.dispatch(RichText.ToggleMark, StandardMarks.Strong) // what is typed next is strong
    session.dispatch(RichText.InsertText, "Ember")
    session.document                                            // immutable: each command made a new one
  // #session

  // #formats
  def markdown(document: Document): String =
    MarkdownCodec.encode(document, MarkdownSupports.everything(), LossPolicy.Strict) match
      case Right(encoded) => encoded.source
      case Left(error)    => sys.error(error.render)            // Strict refuses to lose anything

  def html(document: Document): String =
    DocumentView.renderToHtml(document, ParagraphSupport.views) // the server's HTML, which the browser claims
  // #formats
