# Table

The table shows ten thousand rows with the elements of twenty. It selects, sorts, resizes, and [edits](table-editing.md), over
a list in memory or [one on the server](remote-data.md).

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Tables.scala#imports
import com.anjunar.scalaee.property.{ListProperty, Property, computed}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.control.table.{ColumnResizePolicy, TableColumn, TableRow, TableSelectionMode, TableSort, TableView}
import com.anjunar.scalaee.ui.control.table.TableColumn.*
import com.anjunar.scalaee.ui.control.table.TableView.*
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Button.{button, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{addClass, classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
```

</details>

## A table

[▶ Live example](https://docs.anjunar.com/en/guides/ui/table#a-table "component: ui/table")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Tables.scala#table
final class TableDemo extends ElementComponent:
  val tagName = "div"

  private val books = ListProperty(Book.shelf(1000)*)
  private val word  = Property("Double-click a row.")

  override def compose(): Unit =
    render(this) {
      val table = tableView[Book](books) {
        fixedHeight = 300                       // pixels; without it the table fills its box
        rowHeight = 36
        rowKey = _.id                              // what keeps a selection through a reload
        selectionMode = TableSelectionMode.Multiple
        column[Book, String]("Title") {
          prefWidth = 280
          cell(book => text(book.title) {})
        }
        column[Book, String]("Author") {
          prefWidth = 200
          cell(book => text(book.author) {})
        }
        column[Book, Int]("Year") {
          prefWidth = 90
          cellClasses = Seq("demo-number")
          cell(book => text(book.year.toString) {})
        }
        onRowDoubleClick((book: Book) => word.set(s"${book.title}, ${book.year}"))
      }
      div {
        classes = "demo-actions"
        button("Row 500") { onClick(_ => table.scrollTo(499)) }
        button("Select it") { onClick(_ => table.select(499)) }
        button("Remove the selected") {
          disabled = table.selectedItemsProperty.map(_.isEmpty)
          onClick { _ =>
            val gone = table.selectedItemsProperty.get.toSet
            books.setAll(books.snapshot.filterNot(gone))
          }
        }
      }
      paragraph {
        classes = "demo-result"
        text(computed {
          s"${books().size} books, ${table.selectedIndicesProperty().size} chosen. ${word()}"
        }) {}
      }
    }
```

* `tableView(items) { … }` takes a `ListProperty` and follows it. `column[Book, String]("Title") { … }` adds a column: the type
  of the row, and the type of the value in it.
* `cell` draws the content, with any [elements](elements.md) and components.
* Only the rows in sight exist. While the visitor scrolls, rows leave at one end and enter at the other. Whatever a cell must
  remember therefore belongs into the model, and not into the cell.
* The table fills its box, so the box needs a height. `fixedHeight` gives it one in pixels.

`table.items`, `table.columns` and the holders below are members of the component, which `tableView` answers.

## Rows

[▶ Live example](https://docs.anjunar.com/en/guides/ui/table#rows "component: ui/rows")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Tables.scala#rows
final class RowsDemo extends ElementComponent:
  val tagName = "div"

  private val books = ListProperty(Book.shelf(200)*)

  override def compose(): Unit =
    render(this) {
      tableView[Book](books) {
        fixedHeight = 260
        rowHeight = 32
        variableRowHeight = true                      // 32 is the least, and the first guess
        rowDisabled = _.year < 1900                  // seen, but neither selected nor edited
        rowFactory = _ => new BookRow
        column[Book, String]("Title") {
          prefWidth = 320
          cell { book =>
            div {
              text(book.title) {}
              if book.id % 3 == 0 then
                paragraph { classes = "demo-note"; text(s"Written by ${book.author}.") {} }
            }
          }
        }
        column[Book, Int]("Year") { cell(book => text(book.year.toString) {}) }
      }
    }

/** A row that marks what is older than a hundred years. */
final class BookRow extends TableRow[Book]:
  override protected def renderContent(using AbstractComponent): Unit =
    val old = itemProperty.map(book => book != null && book.year < 1926)
    classIf("demo-old", old)(using this)
    renderCells                                        // the cells the table would have made
```

| Setting | Meaning |
|---|---|
| `rowHeight` | 32 pixels by default. All rows have it, so the table knows where each one stands |
| `variableRowHeight` | measures each row; `rowHeight` is then the least height, and the guess for a row not yet seen |
| `rowDisabled` | rows to read and not to select or edit |
| `rowFactory` | a `TableRow` of your own, with classes and handlers. `renderCells` draws the table's cells |
| `rowKey` | what identifies a row. With it, selection and focus survive a reload |
| `header`, `placeholder` | content above the rows that scrolls with them, and what an empty table shows |

`scrollTo(index)` or `scrollTo(item)` brings a row into sight, `scrollToColumn(column)` a column. `refresh()` draws the cells
again when something changed that no holder reported.

## Selection

| `selectionMode` | Chooses |
|---|---|
| `TableSelectionMode.Single` | one row, the default |
| `TableSelectionMode.Multiple` | several: Ctrl or Cmd adds a row, Shift takes all up to it |

With `cellSelectionEnabled = true`, the same gestures choose cells.

`selectedItemProperty`, `selectedItemsProperty`, `selectedIndicesProperty` and `selectedCellsProperty` are
[holders](state.md), so a button can follow them, as "Remove the selected" does. `select(index)`, `select(item)` and
`clearSelection()` choose from code. The focus is separate from the selection: `focusedIndexProperty` says where the keys are.

`onRowDoubleClick` gets the row's item.

## Columns

[▶ Live example](https://docs.anjunar.com/en/guides/ui/table#columns "component: ui/columns")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Tables.scala#columns
final class ColumnsDemo extends ElementComponent:
  val tagName = "div"

  private val books = ListProperty(Book.shelf(40)*)

  override def compose(): Unit =
    render(this) {
      var author: TableColumn[Book, String] = null
      var year: TableColumn[Book, Int]      = null

      val table = tableView[Book](books) {
        fixedHeight = 260
        // the columns always fill the width
        columnResizePolicy = ColumnResizePolicy.AllColumns
        tableMenuButtonVisible = true                // the menu that shows and hides columns
        columnMenuText = "Columns"
        columnGroup[Book]("Book") {                        // one header above two columns
          column[Book, String]("Title") {
            prefWidth = 300
            minWidth = 160
            headerCell {                                   // a header of your own
              span { classes = "demo-bold"; text("Title") {} }
              text(" (bold)") {}
            }
            cell(book => text(book.title) {})
          }
          author = column[Book, String]("Author") {
            prefWidth = 240
            minWidth = 120
            cell(book => text(book.author) {})
          }
        }
        year = column[Book, Int]("Year") {
          prefWidth = 80
          maxWidth = 120
          reorderable = false                              // it cannot be dragged
          cellClasses = Seq("demo-number")
          cell(book => text(book.year.toString) {})
        }
      }
      div {
        classes = "demo-actions"
        button(year.visibleProperty.map(if _ then "Hide the year" else "Show the year")) {
          onClick(_ => year.visible = !year.visible)
        }
        button("Fit the author") { onClick(_ => table.autoFitColumn(author)) }
        button("Author first") { onClick(_ => table.moveColumn(author, 0)) }
      }
    }
```

Drag the edge of a header to resize its column, and double-click the edge to fit it to its content. Drag the header to move
the column.

| Setting of a column | Meaning |
|---|---|
| `prefWidth`, `minWidth`, `maxWidth` | pixels: 160, 40 and no limit |
| `resizable`, `reorderable` | whether the visitor may |
| `visible` | shows and hides it; also from a holder |
| `headerCell { … }` | a header of your own |
| `headerClasses`, `cellClasses` | classes for the header and for every cell |
| `sortable`, `sortKey`, `sortIndicator` | [sorting](#sorting) |

`columnGroup("Book") { … }` sets one header above several columns. Groups may stand in groups.

`columnResizePolicy` says who pays when a column grows:

| `ColumnResizePolicy` | When one column grows |
|---|---|
| `Unconstrained` | the table becomes wider, and scrolls sideways. The default |
| `AllColumns` | all others shrink |
| `NextColumn`, `SubsequentColumns`, `LastColumn` | the next, all after it, or the last one shrinks |
| `FlexNextColumn`, `FlexLastColumn` | the next or the last one shrinks, and when it can give no more, the one beside it |

With all but the first, the columns fill the width. What is left over is shared: the further `prefWidth` is above `minWidth`,
the more a column gets. `customResizePolicy` takes a function of your own, from the widths to the widths.

`direction = TableDirection.RightToLeft` turns the table for languages that are written that way.

## Sorting

[▶ Live example](https://docs.anjunar.com/en/guides/ui/table#sorting "component: ui/remote-table")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Remote.scala#remote-table
final class RemoteTableDemo extends ElementComponent:
  val tagName = "div"

  private val first = BookQuery(0, 50)
  private val books = Books.startingWith(first, BookServer.read(first))

  override def compose(): Unit =
    render(this) {
      val table = tableView[Book](books) {
        fixedHeight = 300
        rowKey = _.id
        column[Book, String]("Title") {
          prefWidth = 280
          sortable = true                            // a click on the header asks the server
          sortKey = "title"
          cell(book => text(book.title) {})
        }
        column[Book, String]("Author") {
          prefWidth = 200
          sortable = true
          sortKey = "author"
          cell(book => text(book.author) {})
        }
        column[Book, Int]("Year") {
          prefWidth = 90
          sortable = true
          sortKey = "year"
          cell(book => text(book.year.toString) {})
        }
      }
      div {
        classes = "demo-actions"
        button("Pages") { onClick(_ => paging_=(true)(using table)) }
        button("Scrolling") { onClick(_ => paging_=(false)(using table)) }
        button("Row 800") { onClick(_ => table.scrollTo(799)) }
        button("Unsorted") { onClick(_ => table.clearSort()) }
      }
      paragraph {
        classes = "demo-result"
        text(computed {
          val order = table.sortingProperty().map(_.asQueryValue).mkString(" ")
          s"${books.loadedLengthProperty()} rows loaded, sorted by [$order]"
        }) {}
      }
    }
```

A click on the header of a `sortable` column sorts by it, the next one turns the order around, and a third one ends it. With
Shift, a column is added to the order.

The table does not sort the rows itself. It asks the [remote list](remote-data.md#the-list) for another order, and passes
`sortKey` on. The server sees the whole list, which the table does not. A list in memory has no headers to click: sort it where
it is, with `books.setAll(books.snapshot.sortBy(_.title))`, or put a `RemoteLoader` in front of it that sorts.

`sortingProperty` is the order that was asked for. `setSortOrder` and `clearSort` change it from code, and `sort()` asks again
after an error.

## Scrolling and pages

In the browser the table scrolls. `paging = true` shows pages instead, of `pageSize` rows each, 10 by default, with a pager
below. The buttons of the last example switch between the two.

The server always renders a page, with links to the page before and after, and the browser switches to scrolling when it has
taken over. A table can be read without JavaScript that way, and a search engine finds every row. `crawlable = true` with a
`crawlId` goes further: the position in the list and its order are kept in a cookie, and the server renders the rows the
visitor last saw. The address stays as it is.

## Keys

The table is one stop of the Tab key.

| Key | Does |
|---|---|
| up, down, Page Up, Page Down, Home, End | moves the focus, and the selection with it. With Ctrl, the focus alone |
| left, right | moves from cell to cell |
| Shift with any of these | takes the rows between into the selection |
| Space | selects the focused row; with Ctrl, adds it |
| Ctrl+A | all, in the mode `Multiple` |
| Enter, F2 | [edits](table-editing.md) the focused cell |

## Which one to use

| You show | Use |
|---|---|
| a few rows that all fit on the page | [`foreach`](statements.md), with your own elements |
| columns | the table |
| cards of one size, side by side | the [data grid](data-grid.md) |
| one column of entries of different heights | the [virtual list](virtual-list.md) |

<!-- pages: written by docsSync -->

---

[← Data from the server](remote-data.md) · [Contents](../../SUMMARY.md) · [Editing in a table →](table-editing.md)
