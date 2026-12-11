package com.anjunar.blog.model

import java.net.URI
import java.util.{Locale, UUID}

import ember.editor.markdown.{Markdown, MarkdownBlock, MarkdownInline, MarkdownProfile}

import scala.util.control.NonFatal

/** What a post's Markdown holds: the uploaded images it shows, and whether it says anything. */
final case class DocumentInfo(images: Set[UUID], hasContent: Boolean)

/** The rules a post's Markdown has to keep (chapters 19 and 20), on Scala EE's own CommonMark parser instead of
  * commonmark-java: no raw HTML, images only from this blog's uploads and with alternative text, at most 20 of them,
  * links only to the web, mail or this site, and bounds for size and depth. The server checks a document before it
  * saves it; the editor shows the same messages before it sends one.
  */
object PostDocument:

  val MaxChars  = 100000
  val MaxNodes  = 10000
  val MaxDepth  = 32
  val MaxImages = 20

  private val imagePath =
    "^/service/media/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})$".r

  /** The upload a source names: `/service/media/<uuid>` and nothing else. */
  def imageId(source: String): Option[UUID] = Option(source).flatMap {
    case imagePath(id) => Some(UUID.fromString(id))
    case _             => None
  }

  def inspect(source: String): Either[String, DocumentInfo] =
    if source == null || source.length > MaxChars then Left(s"Content must be at most $MaxChars characters.")
    else
      try
        Markdown.parseSyntax(source, MarkdownProfile.commonMarkSafe) match
          case Left(_)       => Left("The Markdown document could not be read.")
          case Right(result) => walk(result.document)
      catch case NonFatal(_) => Left("The Markdown document could not be read.")

  /** Whether a post says anything: a Markdown document with text, code or an image, or plain text that is not blank. */
  def hasContent(source: String, format: ContentFormat): Boolean = format match
    case ContentFormat.MARKDOWN   => inspect(source).exists(_.hasContent)
    case ContentFormat.PLAIN_TEXT => source != null && !source.isBlank

  private type Node = MarkdownBlock | MarkdownInline

  private def walk(document: MarkdownBlock): Either[String, DocumentInfo] =
    val images     = scala.collection.mutable.Set.empty[UUID]
    var pending    = List[(Node, Int)]((document, 0))
    var count      = 0
    var meaningful = false
    var failure    = Option.empty[String]
    while pending.nonEmpty && failure.isEmpty do
      val (node, depth) = pending.head
      pending = pending.tail
      count += 1
      if count > MaxNodes || depth > MaxDepth then failure = Some("The document is too complex.")
      else
        node match
          case _: MarkdownBlock.HtmlBlock | _: MarkdownInline.HtmlInline =>
            failure = Some("Use Markdown; raw HTML is not supported.")
          case image: MarkdownInline.Image =>
            imageId(image.destination) match
              case None => failure = Some("Images must reference an uploaded /service/media/ UUID.")
              case Some(id) =>
                if MarkdownInline.plainText(image.children).isBlank then
                  failure = Some("Every embedded image needs alternative text.")
                else
                  images += id
                  if images.size > MaxImages then failure = Some(s"Use at most $MaxImages distinct embedded images.")
                  meaningful = true
          case link: MarkdownInline.Link if !safeLink(link.destination) =>
            failure = Some("Use an HTTP, HTTPS, mailto or relative link.")
          case MarkdownInline.Text(_, _, value)      => meaningful ||= !value.isBlank
          case MarkdownInline.Code(_, _, literal)    => meaningful ||= !literal.isBlank
          case block: MarkdownBlock.CodeBlock        => meaningful ||= !block.literal.isBlank
          case _                                     => ()
        children(node).foreach(child => pending = (child, depth + 1) :: pending)
    failure.toLeft(DocumentInfo(images.toSet, meaningful))

  private def children(node: Node): Vector[Node] = node match
    case block: MarkdownBlock.Paragraph => block.inlines
    case block: MarkdownBlock.Heading   => block.inlines
    case block: MarkdownBlock.TableCell => block.inlines
    case block: MarkdownBlock           => block.children
    case inline: MarkdownInline         => inline.children

  /** A link to the web, to a mail address or within this site; never protocol-relative or with a backslash. */
  def safeLink(value: String): Boolean =
    if value == null || value.exists(_.isControl) || value.contains('\\') || value.startsWith("//") then false
    else
      try
        val scheme = Option(new URI(value).getScheme)
        scheme.forall(name => Set("http", "https", "mailto").contains(name.toLowerCase(Locale.ROOT)))
      catch case NonFatal(_) => false

  /** A plain text post as Markdown that shows the same text (the editor's conversion, chapter 19). */
  def fromPlainText(value: String): String = Option(value).getOrElse("")
    .replace("\r\n", "\n").replace("\r", "\n")
    .flatMap {
      case '&'       => "&amp;"
      case '<'       => "&lt;"
      case '>'       => "&gt;"
      case character =>
        if "\\`*_{}[]()#+.!|~=-".contains(character) then "\\" + character else character.toString
    }
    .replace("\n", "  \n")
