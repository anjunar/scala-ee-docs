package guides.ember.demo

// #imports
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
// #imports

// #reader
/** A text to edit, and what a function makes of it: read anew after every key. */
abstract class Reader(label: String, first: String) extends ElementComponent:
  val tagName = "div"

  protected def read(source: String): String

  private val source = Property(first)

  override def compose(): Unit =
    addClass("demo-reader")
    render(this) {
      textAreaInput("source", standalone = true) { (area: TextAreaInput) ?=>
        ariaLabel = label
        own(area.value.bindBidirectional(source))
      }
      div { classes = "demo-editor__source"; text(source.map(read)) {} }
    }
// #reader

// #markdown
final class MarkdownReader extends Reader("Markdown source",
      "Markdown\n========\n\n* one  \n* __two__\n\n<u>raw</u> and [bad](javascript:alert)\n"):
  private val bench = Workbench("")

  protected def read(source: String): String =
    val rules = bench.markdownRules
    MarkdownCodec.decode(source, bench.resolved.schema, rules, bench.generator, NodeId("document"),
      MarkdownProfile.commonMarkSafeWithTables) match
      case Left(error)    => error.render
      case Right(decoded) =>
        val again  = MarkdownCodec.encode(decoded.document, rules, LossPolicy.AllowLossy)
        val losses = decoded.diagnostics.map(note => s"! ${note.render}")
        (again.fold(_.render, _.source) +: losses).mkString("\n")
// #markdown

// #html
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
// #html

// #json
final class JsonReader extends Reader("A stored document", Workbench("Stored **text**.\n").json):
  private val bench = Workbench("")

  protected def read(source: String): String =
    DocumentJson.decodeString(source, bench.resolved.schema, bench.codecs) match
      // with the place in the JSON
      case Left(errors)  => errors.map(error => s"! ${error.render}").mkString("\n")
      case Right(result) =>
        DocumentView.renderToHtml(result.document, bench.views, RenderProfile.Content)
          .replaceAll("<!--ui:[^>]*-->", "")
// #json

// #clipboard
/** What a copy puts on the clipboard: the selection in several formats, the richest for this editor. */
final class ClipboardExample extends ElementComponent:
  val tagName = "div"

  private val bench = Workbench("Copy this **formatted phrase** to the next line.\n\nPaste here.\n")
  private val shown = Property("Nothing copied yet.")

  override def compose(): Unit =
    val clipboard = ClipboardService(bench.session, bench.clipboard)
    render(this) {
      child(Surface(bench, "Example document", tools =>
        Vector(tools.history, tools.marks), shown.set
      )) {}
      div {
        classes = "demo-actions"
        button("Select the phrase") { onClick(_ => bench.select("formatted phrase")) }
        button("Show what a copy writes") {
          onClick { _ =>
            shown.set(clipboard.copy() match
              case Left(error) => error.message
              case Right(data) =>
                data.formats.map((mime, value) => s"$mime\n  ${value.take(400)}").mkString("\n\n")
            )
          }
        }
        button("Paste it behind “here”") {
          onClick { _ =>
            clipboard.copy().foreach { data =>
              bench.caretAfter("Paste here")
              clipboard.paste(data)                            // one step for undo
            }
          }
        }
      }
      div { classes = "demo-result"; text(shown) {} }
    }

  override protected def onDispose(): Unit = bench.session.dispose()
// #clipboard
