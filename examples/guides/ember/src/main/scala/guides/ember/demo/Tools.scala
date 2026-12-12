package guides.ember.demo

// #imports
import ember.editor.code.{CodeBlockNode, CodeCommands, CodeInfo}
import ember.editor.core.*
import ember.editor.history.HistoryCommands
import ember.editor.link.{LinkCommands, Links}
import ember.editor.list.{ListCommands, ListItemNode, ListKind, ListNode}
import ember.editor.richtext.*
import ember.editor.table.*
import ember.editor.toolbar.{CommandState, EditorDialogService, ToolbarAction, ToolbarGroup, ToolbarState}
// #imports

/** The toolbar's groups, one per subject; a page takes those it needs.
  *
  * @param available  whether the surface takes changes now; never on the server, which renders the same toolbar
  * @param backToText gives the focus back to the text: the click took it
  * @param asking     where a button asks for an address or a language
  */
final class Tools(
    bench: Workbench,
    available: () => Boolean,
    backToText: () => Unit,
    asking: AskForm,
    service: EditorDialogService
):
  private val session = bench.session

  // #button
  /** A button: a command with its payload, and the question whether it is offered and pressed now. */
  def command[A](id: String, label: String, icon: String, what: EditorCommand[A], payload: A)(
      state: => CommandState
  ): ToolbarAction =
    val action = ToolbarAction.command(id, label, session, what, payload, () => state)
    action.copy(icon = Some(icon), activate = () => action.activate().map(_ => backToText()))
  // #button

  // #states
  /** Offered while there is a caret or a selected text. */
  def ready: CommandState =
    CommandState(available() && session.selection.exists(_.isInstanceOf[RangeSelection]))

  /** The nodes the caret stands in, from the innermost outwards. */
  private def around: Vector[EditorNode] = session.selection match
    case Some(range: RangeSelection) =>
      val document = session.document
      (range.focus.owner +: document.ancestorsOf(range.focus.owner)).flatMap(document.node)
    case _ => Vector.empty

  /** Pressed while one of them is of this kind. */
  def pressedIn(kind: PartialFunction[EditorNode, Boolean]): CommandState =
    ready.copy(pressed = Some(around.exists(kind.applyOrElse(_, _ => false)).toString))

  /** Offered only while one of them is. */
  def offeredIn(kind: PartialFunction[EditorNode, Boolean]): CommandState =
    CommandState(ready.enabled && around.exists(kind.applyOrElse(_, _ => false)))
  // #states

  // #history
  def history: ToolbarGroup = ToolbarGroup("History", Vector(
    command("undo", "Undo (Ctrl+Z)", "undo", HistoryCommands.Undo, ()) {
      CommandState(available() && bench.history.canUndo)
    },
    command("redo", "Redo (Ctrl+Shift+Z)", "redo", HistoryCommands.Redo, ()) {
      CommandState(available() && bench.history.canRedo)
    }
  ))
  // #history

  // #marks
  private def mark(id: String, label: String, icon: String, value: TextMark): ToolbarAction =
    command(id, label, icon, RichText.ToggleMark, value) {
      ToolbarState.mark(session.state, value, available())     // true, false or mixed
    }

  def marks: ToolbarGroup = ToolbarGroup("Text", Vector(
    mark("bold", "Bold (Ctrl+B)", "format_bold", StandardMarks.Strong),
    mark("italic", "Italic (Ctrl+I)", "format_italic", StandardMarks.Emphasis),
    mark("code", "Code (Ctrl+E)", "code", StandardMarks.InlineCode)
  ))
  // #marks

  def allMarks: ToolbarGroup = ToolbarGroup("Text", marks.actions ++ Vector(
    mark("underline", "Underline (Ctrl+U)", "format_underlined", StandardMarks.Underline),
    mark("strike", "Strikethrough", "format_strikethrough", StandardMarks.Strike)
  ))

  // #blocks
  private def heading(level: HeadingLevel, icon: String): ToolbarAction =
    val number = level.level
    command(s"heading-$number", s"Heading $number", icon, RichText.SetHeading, Some(level)) {
      pressedIn { case node: HeadingNode => node.level == level }
    }

  def blocks: ToolbarGroup = ToolbarGroup("Paragraph", Vector(
    command("paragraph", "Paragraph", "notes", RichText.SetHeading, None) {
      pressedIn { case _: ParagraphNode => true }
    },
    heading(HeadingLevel.H2, "looks_two"),
    heading(HeadingLevel.H3, "looks_3"),
    command("quote", "Quote", "format_quote", RichText.Quote, ()) {
      pressedIn { case _: QuoteNode => true }
    },
    command("unquote", "Out of the quote", "format_clear", RichText.Unquote, ()) {
      offeredIn { case _: QuoteNode => true }
    },
    command("rule", "Divider", "horizontal_rule", RichText.InsertThematicBreak, ())(ready)
  ))
  // #blocks

  // #lists
  private def list(id: String, label: String, icon: String, kind: ListKind): ToolbarAction =
    command(id, label, icon, ListCommands.ToggleList, kind) {
      pressedIn { case node: ListNode => node.kind == kind }
    }

  def lists: ToolbarGroup = ToolbarGroup("Lists", Vector(
    list("bullets", "Bulleted list", "format_list_bulleted", ListKind.Unordered),
    list("numbers", "Numbered list", "format_list_numbered", ListKind.Ordered),
    command("indent", "Indent (Ctrl+])", "format_indent_increase", ListCommands.Indent, ()) {
      offeredIn { case item: ListItemNode => session.document.indexOfChild(item.id).exists(_ > 0) }
    },
    command("outdent", "Outdent (Ctrl+[)", "format_indent_decrease", ListCommands.Outdent, ()) {
      offeredIn { case _: ListItemNode => true }
    }
  ))
  // #lists

  // #links
  def links: ToolbarGroup = ToolbarGroup("Link", Vector(
    ToolbarAction("link", "Link …", () => ready, () => askLink(), icon = Some("link")),
    command("unlink", "Remove the link", "link_off", LinkCommands.RemoveLink, ()) {
      CommandState(ready.enabled && linkAtCaret.isDefined)
    }
  ))

  private def linkAtCaret = session.selection
    .collect { case range: RangeSelection => range.focus }
    .flatMap(Links.linkAt(session.document, _))

  private def askLink(): Either[EditorError, Unit] =
    val target = linkAtCaret.map(_.target)
    asking.ask(
      "Address" -> target.fold("https://")(_.url.value),
      "Title"   -> target.flatMap(_.title).getOrElse("")
    // the policy's answer is the error
    ) { (place, address, title) => service.setLink(place, address, title) }
  // #links

  // #code
  def code: ToolbarGroup = ToolbarGroup("Code", Vector(
    command("code-block", "Code block", "code_blocks", CodeCommands.ToggleCodeBlock, CodeInfo.empty) {
      pressedIn { case _: CodeBlockNode => true }
    },
    ToolbarAction("language", "Language …", () => inCode, () => askLanguage(),
      icon = Some("data_object")),
    command("indent-line", "Indent the line", "format_indent_increase",
      CodeCommands.IndentLine, ())(inCode),
    command("outdent-line", "Outdent the line", "format_indent_decrease",
      CodeCommands.OutdentLine, ())(inCode)
  ))

  private def inCode: CommandState = offeredIn { case _: CodeBlockNode => true }

  private def askLanguage(): Either[EditorError, Unit] =
    val info = around.collectFirst { case block: CodeBlockNode => block.info }
      .getOrElse(CodeInfo.empty)
    asking.ask(
      "Language" -> info.language.fold("scala")(_.value),
      "More"     -> info.meta.getOrElse("")
    ) { (place, language, more) =>
      val written = CodeInfo.parse(s"$language $more".trim)
      service.run(place)(_.dispatch(CodeCommands.SetCodeInfo, written))
    }
  // #code

  // #images
  def images: ToolbarGroup = ToolbarGroup("Image", Vector(
    ToolbarAction("image", "Image …", () => CommandState(available() && session.selection.nonEmpty),
      () => askImage(), icon = Some("image"))
  ))

  private def askImage(): Either[EditorError, Unit] =
    val image = service.selectedImage  // the image the selection covers, if it is one
    asking.ask(
      "Address"     -> image.fold("https://")(_.src.value),
      "Description" -> image.fold("")(_.alt)
    ) { (place, address, description) => service.insertImage(place, address, description) }
  // #images

  // #tables
  private def inTable: Boolean =
    available() && Tables.contextAt(session.document, session.selection).isDefined

  private def table[A](id: String, label: String, icon: String)(
      what: EditorCommand[A],
      payload: A
  ): ToolbarAction =
    command(id, label, icon, what, payload)(CommandState(inTable))

  def tables: ToolbarGroup =
    import TableCommands.*
    ToolbarGroup("Table", Vector(
      command("table", "Table", "table_chart", InsertTable, TableSize(rows = 3, columns = 3))(ready),
      table("row-below", "Row below", "arrow_downward")(InsertRow, RowPosition.Below),
      table("row-above", "Row above", "arrow_upward")(InsertRow, RowPosition.Above),
      table("column-after", "Column after", "arrow_forward")(InsertColumn, ColumnPosition.After),
      table("column-before", "Column before", "arrow_back")(InsertColumn, ColumnPosition.Before),
      table("header", "Header row", "vertical_align_top")(ToggleHeaderRow, ()),
      table("left", "Align left", "format_align_left")(SetColumnAlignment, ColumnAlignment.Left),
      table("center", "Centre", "format_align_center")(SetColumnAlignment, ColumnAlignment.Center),
      table("right", "Align right", "format_align_right")(SetColumnAlignment, ColumnAlignment.Right),
      table("delete-row", "Delete the row", "playlist_remove")(DeleteRow, ()),
      table("delete-column", "Delete the column", "remove")(DeleteColumn, ()),
      table("delete-table", "Delete the table", "delete")(DeleteTable, ())
    ))
  // #tables

  def all: Vector[ToolbarGroup] = Vector(history, marks, blocks, lists, links, code, images, tables)
