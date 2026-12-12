package guides.ui.demo

// #imports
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
// #imports

// #books
final case class Book(id: Int, title: String, author: String, year: Int)

object Book:
  private val known = Vector(
    ("The Hobbit", "J. R. R. Tolkien", 1937),
    ("Nineteen Eighty-Four", "George Orwell", 1949),
    ("Siddhartha", "Hermann Hesse", 1922),
    ("The Trial", "Franz Kafka", 1925),
    ("The Magic Mountain", "Thomas Mann", 1924),
    ("Frankenstein", "Mary Shelley", 1818),
    ("Pride and Prejudice", "Jane Austen", 1813)
  )

  def shelf(count: Int): Vector[Book] = Vector.tabulate(count) { index =>
    val (title, author, year) = known(index % known.size)
    val copy = index / known.size + 1
    Book(index + 1, if copy == 1 then title else s"$title, copy $copy", author, year)
  }
// #books

// #table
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
// #table

// #columns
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
// #columns

// #rows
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
// #rows
