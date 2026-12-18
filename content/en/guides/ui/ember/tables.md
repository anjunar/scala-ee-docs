# Tables

`TableExtension` brings tables with a header row, alignment and a selection of cells. They are always rectangular.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/tables "component: ember/tables")

Tab goes to the next cell, and from the last one into a new row. Drag over several cells and press Delete: the cells are emptied, the
table stays. Escape turns the selection back into a caret.

<details><summary>Imports</summary>

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#imports
import ember.editor.clipboard.{ClipboardData, ClipboardService}
import ember.editor.code.{CodeCommands, CodeInfo}
import ember.editor.core.*
import ember.editor.image.*
import ember.editor.link.{LinkCommands, LinkTarget, LinkUrlPolicy}
import ember.editor.list.{ListCommands, ListKind}
import ember.editor.richtext.*
import ember.editor.table.*
import guides.ember.demo.Workbench
```

</details>

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#tables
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
```

| Command | Payload |
|---|---|
| `TableCommands.InsertTable` | `TableSize(rows = 3, columns = 3)` |
| `InsertRow`, `InsertColumn` | `RowPosition.Above` or `Below`, `ColumnPosition.Before` or `After` |
| `DeleteRow`, `DeleteColumn`, `DeleteTable` | none; with several cells selected, all their rows or columns |
| `ToggleHeaderRow` | none |
| `SetColumnAlignment` | `ColumnAlignment.Left`, `Center`, `Right` or `Default` |
| `MoveToCell` | `CellDirection.Next` or `Previous`; what Tab does |
| `SelectCells` | two cells, the corners |
| `CollapseCellSelection` | none; what Escape does |

## Selecting cells

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#cells
val nodes = session.document.inDocumentOrder.toVector
val table = nodes.collectFirst { case node: TableNode => node.id }.get
val cells = nodes.collect { case cell: TableCellNode => cell.id }
// from "Core" to "View"
session.dispatch(TableCommands.SelectCells, cells(2) -> cells(5))
assertEquals(session.selection, Some(TableSelection(table, cells(2), cells(5))))

session.dispatch(RichText.DeleteBackward)  // empties the cells, keeps the table
assertEquals(bench.markdown, head + "|  |  |\n|  |  |\n")
```

A `TableSelection` is the rectangle between two cells, as it is when somebody asks. A row that is inserted in between belongs to it.
The browser cannot select a rectangle, so `TableSelectionView` paints it, from outside the document.

## What is in a cell

Blocks: a paragraph, two of them, a list. JSON and HTML store that. Markdown has room for one line, so
[its export](markdown.md#what-markdown-cannot-say) reports the rest as lost, as it does a table without a header row.

A table, its rows and its cells are three types of node. The table knows whether it has a header and how its columns are aligned, and
hands it down to the cells. Pasted HTML is rarely that tidy. It gets its missing cells when it enters the session, and is not
refused.

A cell may span several columns and rows (`ColumnSpan`, `RowSpan`). Markdown has no word for that.

## In your own editor

Tables are in no bundle; whoever wants them says so in each place. The [workbench](extensions.md) of these examples does:

```scala src=guides/ember/src/main/scala/guides/ember/demo/Workbench.scala#formats
val html          = TableSupport.everything ++ feature.html   // how each node looks as HTML
val semantic      = ViewSupport.semantic(html)                // the same as components
// the editor's: a node may have a component of its own
val views         = feature.views ++ semantic
val codecs        = StandardJsonSupport.everything(links, media) ++ TableSupport.json ++ feature.json
val markdownRules =
  feature.markdown ++ MarkdownSupports.everything(links, media) ++ TableSupport.markdownRules
```

The browser part takes `TableBindings.keyboard`, `TableBindings.tabNavigation` if Tab is to move between cells, and
`TableSelectionView` for the rectangle ([Input and keys](input.md)).

<!-- pages: written by docsSync -->

---

[← Images and uploads](images.md) · [Contents](../../../SUMMARY.md) · [Undo and redo →](history.md)
