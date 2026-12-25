package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.{DocPage, DocsCatalog, DocsSearchIndex}
import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Anchor.{anchor, href, href_=, rel, rel_=, target, target_=}
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaHidden, ariaHidden_=, ariaLabel, ariaLabel_=, id, id_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import ember.editor.markdown.{ListKind, Markdown, MarkdownBlock, MarkdownInline, MarkdownProfile, SyntaxId, TableAlignment}

/** A heading of a page, for its table of contents. */
final case class OutlineEntry(level: Int, anchor: String, title: String)

/** A page's Markdown, parsed once by Ember's parser: its blocks and its outline. */
final class DocDocument private (val blocks: Vector[MarkdownBlock], val anchors: Map[SyntaxId, String], val outline: Vector[OutlineEntry])

object DocDocument {

  def parse(source: String): DocDocument =
    Markdown.parseSyntax(source, MarkdownProfile.commonMarkSafeWithTables) match {
      case Left(error) => throw new IllegalArgumentException(s"The page's Markdown is not read: ${error.message}")
      case Right(result) =>
        val anchors = Map.newBuilder[SyntaxId, String]
        val outline = Vector.newBuilder[OutlineEntry]
        val used    = scala.collection.mutable.Map.empty[String, Int]
        def walk(block: MarkdownBlock): Unit = block match {
          case heading: MarkdownBlock.Heading =>
            val title = MarkdownInline.plainText(heading.inlines)
            val base  = DocsSearchIndex.slug(title)
            val count = used.getOrElse(base, 0)
            used(base) = count + 1
            val anchor = if (count == 0) base else s"$base-$count"
            anchors += heading.id -> anchor
            outline += OutlineEntry(heading.level, anchor, title)
          case other => other.children.foreach(walk)
        }
        result.document.children.foreach(walk)
        new DocDocument(result.document.children, anchors.result(), outline.result())
    }

  /** The live example a paragraph places: on GitHub it is a link to the site, whose title names the component. */
  def component(paragraph: MarkdownBlock.Paragraph): Option[String] = paragraph.inlines match {
    case Vector(link: MarkdownInline.Link) => link.title.filter(_.startsWith("component: ")).map(_.stripPrefix("component: "))
    case _                                 => None
  }
}

/** A page's text as components: headings with anchors, code blocks, tables, notes, links to other pages through the
  * router, and the live components a page places by name.
  */
final class MarkdownView(document: DocDocument, page: DocPage, mount: DocsMount) extends ElementComponent {
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      classes = "doc-body"
      blocks(document.blocks)
    }

  private def blocks(items: Vector[MarkdownBlock])(using AbstractComponent): Unit = items.foreach(block)

  private def block(item: MarkdownBlock)(using AbstractComponent): Unit = item match {
    case value: MarkdownBlock.Paragraph =>
      DocDocument.component(value) match {
        case None => paragraph { inlines(value.inlines) }
        case Some(name) =>
          mount.components.get(name) match {
            case Some(make) => child(make(mount)) {}
            case None       => paragraph { classes = "doc-missing"; text(s"No component named '$name'.") {} }
          }
      }

    case value: MarkdownBlock.Heading =>
      val name = document.anchors.getOrElse(value.id, "")
      heading(math.min(math.max(value.level, 2), 6)) {
        id = name
        inlines(value.inlines)
        anchor() {
          classes = "doc-anchor"
          href = s"#$name"
          ariaLabel = DocsMessages.linkToSection
          text("#") {}
        }
      }

    case value: MarkdownBlock.CodeBlock => code(value)

    case value: MarkdownBlock.BlockQuote => quote(value)

    case value: MarkdownBlock.MarkdownList =>
      val name = value.kind match {
        case _: ListKind.Ordered => "ol"
        case _                   => "ul"
      }
      tag(name) {
        value.kind match {
          case ListKind.Ordered(start, _) if start != 1 => AttributeDsl.setAttribute("start", start.toString)
          case _                                        => ()
        }
        value.children.foreach { entry =>
          tag("li") {
            entry.children.foreach {
              case only: MarkdownBlock.Paragraph if value.tight => inlines(only.inlines)
              case other                                        => block(other)
            }
          }
        }
      }

    case value: MarkdownBlock.Table => table(value)

    case _: MarkdownBlock.ThematicBreak => tag("hr") {}

    case value: MarkdownBlock.HtmlBlock => tag("pre") { text(value.literal.stripSuffix("\n").stripPrefix("\n")) {} }

    case other => blocks(other.children)
  }

  // ---- code -----------------------------------------------------------------------------------------------------

  private def code(value: MarkdownBlock.CodeBlock)(using AbstractComponent): Unit = {
    val info     = value.fence.map(_.info.trim).getOrElse("")
    val words    = info.split("\\s+").filter(_.nonEmpty).toVector
    val language = words.headOption.filterNot(_.contains("=")).getOrElse("")
    def named(key: String): Option[String] =
      words.collectFirst { case word if word.startsWith(s"$key=") => word.substring(key.length + 1).replace("\"", "") }
    val literal = value.literal.stripSuffix("\n")

    val label = named("title")
      .orElse(named("src").map(MarkdownView.sourceLabel))
      .getOrElse(if (language.isEmpty) "text" else language)
    // "fold": the code stands behind its label, such as the imports of the examples on a page.
    if (words.contains("fold"))
      tag("details") {
        classes = "doc-fold"
        tag("summary") { text(label.replace('_', ' ')) {} }
        child(new CodeBlock(language, label.replace('_', ' '), literal)) {}
      }
    else child(new CodeBlock(language, label, literal)) {}
  }

  // ---- notes ----------------------------------------------------------------------------------------------------

  private val Kinds = Map(
    "NOTE"      -> DocsMessages.note,
    "TIP"       -> DocsMessages.tip,
    "IMPORTANT" -> DocsMessages.important,
    "WARNING"   -> DocsMessages.warning
  )

  /** `> [!NOTE]` and its relatives, as GitHub writes them, are notes; any other quote stays a quote. */
  private def quote(value: MarkdownBlock.BlockQuote)(using AbstractComponent): Unit = {
    val marked = value.children.headOption.collect { case first: MarkdownBlock.Paragraph =>
      val head = first.inlines.takeWhile {
        case _: MarkdownInline.SoftBreak | _: MarkdownInline.HardBreak => false
        case _                                                         => true
      }
      val mark = MarkdownInline.plainText(head).trim
      val kind = if (mark.startsWith("[!") && mark.endsWith("]")) Kinds.keys.find(_ == mark.substring(2, mark.length - 1)) else None
      kind.map(found => (found, first.inlines.drop(head.length + 1)))
    }.flatten

    marked match {
      case Some((kind, rest)) =>
        tag("aside") {
          classes = Seq("doc-note", s"doc-note--${DocsSearchIndex.lower(kind)}")
          paragraph {
            classes = "doc-note__title"
            span { classes = "doc-note__icon"; ariaHidden = true }
            text(Kinds(kind)) {}
          }
          if (rest.nonEmpty) paragraph { inlines(rest) }
          blocks(value.children.drop(1))
        }
      case None => tag("blockquote") { blocks(value.children) }
    }
  }

  // ---- tables ---------------------------------------------------------------------------------------------------

  private def table(value: MarkdownBlock.Table)(using AbstractComponent): Unit = {
    val rows           = value.children.collect { case row: MarkdownBlock.TableRow => row }
    val (head, body)   = rows.partition(_.header)
    def cells(row: MarkdownBlock.TableRow, name: String)(using AbstractComponent): Unit =
      tag("tr") {
        row.children.foreach {
          case cell: MarkdownBlock.TableCell =>
            tag(name) {
              cell.alignment match {
                case TableAlignment.Right  => classes = "doc-align-right"
                case TableAlignment.Center => classes = "doc-align-center"
                case _                     => ()
              }
              inlines(cell.inlines)
            }
          case _ => ()
        }
      }
    div {
      classes = "doc-table"
      tag("table") {
        if (head.nonEmpty) tag("thead") { head.foreach(cells(_, "th")) }
        tag("tbody") { body.foreach(cells(_, "td")) }
      }
    }
  }

  // ---- inline text ----------------------------------------------------------------------------------------------

  /** Neighbouring texts become one text node, as the browser's parser reads them back. */
  private def inlines(items: Vector[MarkdownInline])(using AbstractComponent): Unit = {
    val pending = new StringBuilder
    def flush(): Unit = if (pending.nonEmpty) {
      text(pending.toString) {}
      pending.clear()
    }
    items.foreach {
      case MarkdownInline.Text(_, _, value)         => pending.append(value)
      case MarkdownInline.HtmlInline(_, _, literal) => pending.append(literal)
      case _: MarkdownInline.SoftBreak              => pending.append(' ')
      case _: MarkdownInline.HardBreak =>
        flush()
        tag("br") {}
      case MarkdownInline.Code(_, _, literal) =>
        flush()
        tag("code") { text(literal) {} }
      case value: MarkdownInline.Emphasis =>
        flush()
        tag("em") { inlines(value.children) }
      case value: MarkdownInline.Strong =>
        flush()
        tag("strong") { inlines(value.children) }
      case value: MarkdownInline.Link =>
        flush()
        link(value)
      case value: MarkdownInline.Image =>
        flush()
        tag("img") {
          AttributeDsl.setAttribute("src", value.destination)
          AttributeDsl.setAttribute("alt", MarkdownInline.plainText(value.children))
          AttributeDsl.setAttribute("loading", "lazy")
        }
    }
    flush()
  }

  /** A link to another page's file goes through the router; a fragment stays on the page; anything else leaves the site. */
  private def link(value: MarkdownInline.Link)(using AbstractComponent): Unit = {
    val destination = value.destination
    val external    = destination.matches("^[a-z][a-z0-9+.-]*:.*") || destination.startsWith("//")
    if (external) {
      anchor() {
        href = destination
        if (destination.startsWith("http")) {
          target = "_blank"
          rel = "noopener noreferrer"
        }
        inlines(value.children)
      }
    } else if (destination.startsWith("#")) {
      anchor() { href = destination; inlines(value.children) }
    } else {
      val (file, fragment) = destination.indexOf('#') match {
        case -1 => (destination, "")
        case at => (destination.substring(0, at), destination.substring(at))
      }
      val path = if (file.startsWith("/")) file else DocsCatalog.pathOf(page.file, file)
      routerLink(mount.href(path) + fragment, activeClass = "is-current") { inlines(value.children) }
    }
  }
}

object MarkdownView {

  /** Formats a snippet `src=` path into a concise, meaningful label (`shared / Task.scala`, `backend (jvm) / ServerMain.scala`,
    * `project / plugins.sbt`, `build.sbt`).
    */
  def sourceLabel(reference: String): String = {
    val path  = reference.takeWhile(_ != '#')
    val parts = path.split("/").toVector.filter(_.nonEmpty)
    val file  = parts.lastOption.getOrElse(path)
    val srcAt = parts.indexOf("src")
    if (srcAt >= 2) {
      val module = parts(srcAt - 1)
      val scope  = parts.lift(srcAt + 1)
      val lang   = parts.lift(srcAt + 2)
      val tag = (scope, lang) match {
        case (Some("test"), _)         => " (test)"
        case (_, Some("scalajvm"))     => " (jvm)"
        case (_, Some("scalajs"))      => " (js)"
        case (_, Some("resources"))    => " (resources)"
        case _                         => ""
      }
      s"$module$tag / $file"
    } else if (parts.size >= 3 && (parts(parts.size - 2) == "project" || parts(parts.size - 2) == "public")) {
      s"${parts(parts.size - 2)} / $file"
    } else file
  }
}
