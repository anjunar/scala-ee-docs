package guides.ember

// #imports
import ember.editor.clipboard.{ClipboardData, ClipboardService}
import ember.editor.code.{CodeCommands, CodeInfo}
import ember.editor.core.*
import ember.editor.image.*
import ember.editor.link.{LinkCommands, LinkTarget, LinkUrlPolicy}
import ember.editor.list.{ListCommands, ListKind}
import ember.editor.richtext.*
import ember.editor.table.*
import guides.ember.demo.Workbench
// #imports

class FeatureSuite extends munit.FunSuite:

  test("marks") {
    // #marks
    val bench = Workbench("Select this **important sentence**.\n")
    bench.select("this")
    bench.session.dispatch(RichText.ToggleMark, StandardMarks.Emphasis)
    assertEquals(bench.markdown, "Select *this* **important sentence**.\n")

    bench.select("important sentence")
    // all of it is strong: so it goes
    bench.session.dispatch(RichText.ToggleMark, StandardMarks.Strong)
    assertEquals(bench.markdown, "Select *this* important sentence.\n")
    // #marks

    // #typing-marks
    bench.caretAfter("Select ")
    // nothing selected: what is typed next
    bench.session.dispatch(RichText.ToggleMark, StandardMarks.Strong)
    assert(RangeFormatting.activeMarks(bench.session.state).contains(StandardMarks.Strong.markId))
    bench.session.dispatch(RichText.InsertText, "all")
    assertEquals(bench.markdown, "Select **all***this* important sentence.\n")
    // #typing-marks
  }

  test("blocks") {
    // #blocks
    val bench   = Workbench("A title\n")
    val session = bench.session
    session.dispatch(RichText.SetHeading, Some(HeadingLevel.H2))
    bench.caretAfter("title")
    session.dispatch(RichText.InsertParagraph)  // Enter at the end of a heading: a paragraph
    session.dispatch(RichText.InsertText, "One line,")
    session.dispatch(RichText.InsertBreak, BreakKind.Hard)
    session.dispatch(RichText.InsertText, "and another.")
    session.dispatch(RichText.InsertParagraph)
    session.dispatch(RichText.InsertText, "Said Ada.")
    session.dispatch(RichText.Quote)
    assertEquals(bench.markdown, "## A title\n\nOne line,\\\nand another.\n\n> Said Ada.\n")

    session.dispatch(RichText.Unquote)
    session.dispatch(RichText.InsertThematicBreak)
    // #blocks
    assertEquals(bench.markdown, "## A title\n\nOne line,\\\nand another.\n\nSaid Ada.\n\n---\n")
  }

  test("deleting") {
    // #delete
    val bench = Workbench("A family: 👨‍👩‍👧\n\nNext\n")
    bench.caretAfter("👨‍👩‍👧")
    // one character for a reader, eight for a String
    bench.session.dispatch(RichText.DeleteBackward)
    assertEquals(bench.markdown, "A family: \n\nNext\n")

    bench.session.dispatch(RichText.DeleteForward)  // at the end: the next paragraph joins
    assertEquals(bench.session.document.childrenOf(bench.session.document.rootId).size, 1)
    // #delete
  }

  test("lists") {
    // #lists
    val bench   = Workbench("First\n\nSecond\n\nThird\n")
    val session = bench.session
    for word <- Vector("First", "Second", "Third") do
      bench.caretAfter(word)
      // and it joins the list above
      session.dispatch(ListCommands.ToggleList, ListKind.Unordered)
    assertEquals(bench.markdown, "- First\n- Second\n- Third\n")

    bench.caretAfter("Second")
    session.dispatch(ListCommands.Indent)       // into the item above it
    assertEquals(bench.markdown, "- First\n  - Second\n- Third\n")
    session.dispatch(ListCommands.Outdent)

    session.dispatch(RichText.InsertParagraph)  // Enter: a new item
    session.dispatch(RichText.InsertParagraph)  // Enter in an empty one: the list ends
    session.dispatch(RichText.InsertText, "Outside")
    assertEquals(bench.markdown, "- First\n- Second\n\nOutside\n\n- Third\n")
    // #lists
  }

  test("links") {
    // #links
    val bench = Workbench("Read the manual first.\n")
    bench.select("the manual")
    // checked and normalised
    val address = bench.links.parse(" HTTPS://example.com/Manual ").toOption.get
    bench.session.dispatch(LinkCommands.SetLink, LinkTarget(address, Some("All of it")))
    val linked = "[the manual](https://example.com/Manual \"All of it\")"
    assertEquals(bench.markdown, s"Read $linked first.\n")

    bench.caretAfter("the man")  // anywhere in the link
    bench.session.dispatch(LinkCommands.RemoveLink)
    assertEquals(bench.markdown, "Read the manual first.\n")
    // #links

    // #link-policy
    val tricks = Vector(
      "javascript:alert(1)", "java\tscript:alert(1)",
      "JaVaScRiPt:alert(1)", "&#106;avascript:alert(1)"
    )
    tricks.foreach(trick => assert(LinkUrlPolicy.default.parse(trick).isLeft, trick))

    val intranet = LinkUrlPolicy(schemes = Set("https"), allowRelative = false)
    assert(intranet.parse("/pages/1").isLeft)
    assert(LinkUrlPolicy.internalOnly.parse("/pages/1").isRight)
    // #link-policy
  }

  test("code") {
    // #code
    val bench = Workbench("val x = 1\n")
    bench.session.dispatch(CodeCommands.ToggleCodeBlock, CodeInfo.of("scala"))
    bench.caretAfter("val x = 1")
    bench.session.dispatch(RichText.InsertParagraph)  // Enter: a new line of the same block
    bench.session.dispatch(RichText.InsertText, "println(x)")
    bench.session.dispatch(CodeCommands.IndentLine)
    assertEquals(bench.markdown, "```scala\nval x = 1\n  println(x)\n```\n")

    bench.session.dispatch(CodeCommands.SetCodeInfo, CodeInfo.parse("scala {highlight=2}"))
    bench.session.dispatch(CodeCommands.OutdentLine)
    assertEquals(bench.markdown, "```scala {highlight=2}\nval x = 1\nprintln(x)\n```\n")
    // #code

    // #code-back
    bench.session.dispatch(CodeCommands.ToggleCodeBlock, CodeInfo.empty)
    assertEquals(bench.markdown, "val x = 1\n\nprintln(x)\n")  // one line, one paragraph
    // #code-back
  }

  test("images") {
    // #images
    val bench   = Workbench("Before after\n")
    val address = bench.media.parse("/media/harbour.webp").toOption.get
    bench.caretAfter("Before ")
    bench.session.dispatch(
      ImageCommands.InsertImage,
      ImageNode(NodeId("boats"), MediaReference(address, Some(MediaId("17"))), alt = "Boats")
    )
    assertEquals(bench.markdown, "Before ![Boats](/media/harbour.webp)after\n")

    bench.session.update(_.select(NodeSelection(Set(NodeId("boats")))))
    bench.session.dispatch(ImageCommands.UpdateImage, image =>
      image.copy(width = PositivePixels.parse(320), alt = "Two boats")
    )
    assert(bench.json.contains(""""width": 320""") && bench.json.contains(""""mediaId": "17""""))
    // #images

    // #media-policy
    val default = MediaUrlPolicy.default
    assert(default.parse("https://example.com/a.png").isRight)
    val refused = Vector("http://example.com/a.png", "data:image/png;base64,AAAA", "//example.com/a.png")
    refused.foreach(address => assert(default.parse(address).isLeft, address))

    val ours = MediaUrlPolicy(hosts = Some(Set("cdn.example.com")))
    // loads from evil.example
    assert(ours.parse("https://cdn.example.com@evil.example/a.png").isLeft)
    // #media-policy
  }

  test("tables") {
    // #tables
    val bench   = Workbench("| Module | Purpose |\n| --- | --- |\n| Core | Document |\n")
    val session = bench.session
    bench.caretAfter("Document")
    // Tab in the last cell: a new row
    session.dispatch(TableCommands.MoveToCell, CellDirection.Next)
    session.dispatch(RichText.InsertText, "UI")
    session.dispatch(TableCommands.MoveToCell, CellDirection.Next)
    session.dispatch(RichText.InsertText, "View")
    session.dispatch(TableCommands.SetColumnAlignment, ColumnAlignment.Right)
    val head = "| Module | Purpose |\n| --- | ---: |\n"
    assertEquals(bench.markdown, head + "| Core | Document |\n| UI | View |\n")
    // #tables

    // #cells
    val nodes = session.document.inDocumentOrder.toVector
    val table = nodes.collectFirst { case node: TableNode => node.id }.get
    val cells = nodes.collect { case cell: TableCellNode => cell.id }
    // from "Core" to "View"
    session.dispatch(TableCommands.SelectCells, cells(2) -> cells(5))
    assertEquals(session.selection, Some(TableSelection(table, cells(2), cells(5))))

    session.dispatch(RichText.DeleteBackward)  // empties the cells, keeps the table
    assertEquals(bench.markdown, head + "|  |  |\n|  |  |\n")
    // #cells
  }

  test("the clipboard without a browser") {
    // #clipboard
    val bench     = Workbench("Copy this **formatted phrase**.\n\nPaste here.\n")
    val clipboard = ClipboardService(bench.session, bench.clipboard)
    bench.select("formatted phrase")
    val data = clipboard.copy().toOption.get
    assertEquals(data.formats.keySet, Set("application/x-ember-editor+json", "text/html", "text/plain"))
    assertEquals(data.get("text/html"), Some("<p><strong>formatted phrase</strong></p>"))

    bench.caretAfter("Paste here")
    clipboard.paste(data)
    assertEquals(bench.markdown, "Copy this **formatted phrase**.\n\nPaste here**formatted phrase**.\n")
    // #clipboard

    // #paste-html
    val html    = "<p onclick='x()'>from <b>a page</b><script>x()</script></p>"
    val foreign = ClipboardData(Map("text/html" -> html))
    val pasted  = clipboard.paste(foreign).toOption.get
    assertEquals(pasted.mime, "text/html")    // the richest format that could be read
    assertEquals(pasted.diagnostics.size, 2)  // the script and the attribute are gone
    assert(bench.markdown.contains("from **a page**"))
    // #paste-html
  }
