package guides.ember

// #imports
import ember.editor.core.*
import ember.editor.html.{HtmlAttribute, HtmlImport, HtmlLoss}
import ember.editor.json.*
import ember.editor.markdown.*
import ember.editor.richtext.{RichText, StandardMarks}
import ember.editor.standard.{StandardHtmlImport, StandardJsonSupport}
import ember.editor.ui.DocumentView
import guides.ember.demo.*
// #imports

class FormatSuite extends munit.FunSuite:

  test("markdown and its losses") {
    // #losses
    val bench = Workbench("A word.\n")
    bench.select("word")
    // Markdown has no underline
    bench.session.dispatch(RichText.ToggleMark, StandardMarks.Underline)

    val document = bench.session.document
    val strict   = MarkdownCodec.encode(document, bench.markdownRules, LossPolicy.Strict)
    // no text at all
    assert(strict.left.exists(_.isInstanceOf[MarkdownError.WouldLose]))

    val lossy = MarkdownCodec.encode(document, bench.markdownRules, LossPolicy.AllowLossy).toOption.get
    assertEquals(lossy.source, "A word.\n")
    assertEquals(lossy.losses.size, 1)  // and what is missing in it
    // #losses
  }

  test("markdown is written in one way") {
    // #canonical
    val bench = Workbench("Title\n=====\n\n* one\n* two\n\n__strong__  \nnext line\n")
    assertEquals(bench.markdown, "# Title\n\n- one\n- two\n\n**strong**\\\nnext line\n")
    // #canonical
  }

  test("where a node came from") {
    // #source-map
    val bench   = Workbench("")
    val source  = "# Title\n\nSome *words*.\n"
    val decoded = MarkdownCodec.decode(
      source, bench.resolved.schema, bench.markdownRules, bench.generator, rootId = NodeId("document")
    ).toOption.get
    // the node of this place in the source
    val node    = decoded.sourceMap.nodeAt(source.indexOf("words")).get
    val span    = decoded.sourceMap.spanOf(node).get
    assertEquals(source.substring(span.start, span.end), "words")
    // #source-map
  }

  test("markdown as syntax") {
    // #syntax
    val source   = "# One\n\nText\n\n## Two\n"
    val parsed   = Markdown.parseSyntax(source, MarkdownProfile.blocksOnly).toOption.get
    val headings = parsed.document.children.collect {
      case MarkdownBlock.Heading(_, span, _, _, _) => source.substring(span.start, span.end).trim
    }
    assertEquals(headings, Vector("# One", "## Two"))
    // #syntax
  }

  test("a document as JSON") {
    // #json
    val bench  = Workbench("# Title\n\nSome **words**.\n")
    val stored = DocumentJson.encodeToString(bench.session.document, bench.codecs).toOption.get
    val read   = DocumentJson.decodeString(stored, bench.resolved.schema, bench.codecs).toOption.get
    // byte for byte
    assertEquals(DocumentJson.encodeToString(read.document, bench.codecs), Right(stored))
    // #json

    // #json-errors
    val broken = stored.replace("\"codecVersion\":1", "\"codecVersion\":9")
    val errors = DocumentJson.decodeString(broken, bench.resolved.schema, bench.codecs)
      .left.getOrElse(Vector.empty)
    // written by a newer build
    assert(errors.forall(_.isInstanceOf[DecodeError.UnsupportedCodecVersion]))
    // #json-errors
  }

  test("a node this application does not know") {
    // #unknown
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
    // #unknown
  }

  test("a stored document is brought up to date") {
    // #migration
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
    // #migration
  }

  test("HTML out of a document, and into one") {
    // #html
    val bench = Workbench("# Title\n\nSome **words**.\n")
    val html  = bench.content.replaceAll("<!--.*?-->", "")  // the marks of the server rendering
    assertEquals(html, "<article><h1><span>Title</span></h1>" +
      "<p><span>Some </span><span><strong>words</strong></span><span>.</span></p></article>")
    // #html

    // #attributes
    assert(HtmlAttribute.parse("href", "/people").isDefined)
    // no such attribute can be written
    assert(HtmlAttribute.parse("onclick", "steal()").isEmpty)
    assert(HtmlAttribute.parse("style", "position: fixed").isEmpty)
    // #attributes
  }

  test("HTML from somewhere else") {
    // #html-import
    val bench = Workbench("")
    val page  = """<h2 style="color:red">News</h2>Loose <b>text</b><script>steal()</script>
                  |<a href="javascript:steal()">More</a> <blink>now</blink>""".stripMargin
    val rules = StandardHtmlImport.everything(bench.links, bench.media)
    val read  = HtmlImport.imported(
      page, bench.resolved.schema, rules, bench.generator, rootId = NodeId("document")
    ).toOption.get

    val markdown = MarkdownCodec.encode(read.document, bench.markdownRules).map(_.source)
    assertEquals(markdown, Right("## News\n\nLoose **text** More now\n"))
    assertEquals(read.diagnostics.map(_.kind).toSet, Set(
      HtmlLoss.DroppedAttribute, HtmlLoss.DroppedElement, HtmlLoss.RefusedUrl, HtmlLoss.UnwrappedElement
    ))
    // #html-import
  }
