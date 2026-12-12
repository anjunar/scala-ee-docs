package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{ListProperty, Property, computed}
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.control.data.{RemoteListProperty, RemoteLoader, RemotePage, RemoteSort}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Button.{button, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.statement.{foreach, when}

import scala.concurrent.{Future, Promise}
import scala.scalajs.js.timers.setTimeout
// #imports

import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.control.table.TableColumn.*
import com.anjunar.scalaee.ui.control.table.TableView
import com.anjunar.scalaee.ui.control.table.TableView.*
import com.anjunar.scalaee.ui.control.datagrid.DataGrid
import com.anjunar.scalaee.ui.control.virtuallist.VirtualListView

// #server
/** What a page of books is asked with. */
final case class BookQuery(offset: Int, limit: Int, sort: Vector[RemoteSort] = Vector.empty)

/** Stands for the server: a thousand books, a third of a second away. */
object BookServer:
  private val books = Book.shelf(1000)
  var broken        = false

  def page(query: BookQuery): Future[RemotePage[Book, BookQuery]] =
    val answer = Promise[RemotePage[Book, BookQuery]]()
    setTimeout(350) {
      if broken then answer.failure(IllegalStateException("The server does not answer."))
      else answer.success(read(query))
    }
    answer.future

  def read(query: BookQuery): RemotePage[Book, BookQuery] =
    val items = sorted(query.sort).slice(query.offset, query.offset + query.limit)
    val next  = query.offset + items.size
    RemotePage(
      items,
      offset = Some(query.offset),                         // where these items belong
      nextQuery = Option.when(next < books.size)(query.copy(offset = next)),
      totalCount = Some(books.size)
    )

  private def sorted(by: Vector[RemoteSort]): Vector[Book] =
    by.reverse.foldLeft(books) { (list, sort) =>           // the first key counts most
      val up = sort.field match
        case "title"  => list.sortBy(_.title)
        case "author" => list.sortBy(_.author)
        case "year"   => list.sortBy(_.year)
        case _        => list
      if sort.ascending then up else up.reverse
    }
// #server

// #remote
object Books:
  def list(query: BookQuery): RemoteListProperty[Book, BookQuery] = RemoteListProperty(
    RemoteLoader(BookServer.page),
    query,
    sortUpdater = Some((query, sort) => query.copy(offset = 0, sort = sort.toVector)),
    rangeQueryUpdater = Some((query, from, size) => query.copy(offset = from, limit = size))
  )
// #remote

// #first
  /** A list that has its first page already, such as one the server rendered the page with. */
  def startingWith(query: BookQuery, first: RemotePage[Book, BookQuery]) =
    val books = RemoteListProperty(
      RemoteLoader(BookServer.page),
      query,
      initialItems = first.items,
      sortUpdater = Some((query, sort) => query.copy(offset = 0, sort = sort.toVector)),
      rangeQueryUpdater = Some((query, from, size) => query.copy(offset = from, limit = size))
    )
    books.totalCountProperty.set(first.totalCount)
    books.nextQueryProperty.set(first.nextQuery)
    books.hasMoreProperty.set(first.nextQuery.nonEmpty)
    books
// #first

// #more
final class LoadMoreDemo extends ElementComponent:
  val tagName = "div"

  private val books = Books.list(BookQuery(0, 4))
  private val shown = Property(Vector.empty[Book])         // what is loaded, for a statement

  override def compose(): Unit =
    render(this) {
      own(books.observeChanges(_ => shown.set(books.get.toVector)))
      ul {
        foreach(shown, _.id)(book => li { text(book.map(b => s"${b.title}, ${b.year}")) {} })
      }
      when(books.errorProperty.map(_.nonEmpty)) {
        paragraph {
          classes = "demo-error"
          text(books.errorProperty.map(_.fold("")(_.getMessage))) {}
        }
      }
      div {
        classes = "demo-actions"
        button(books.loadingProperty.map(if _ then "Loading …" else "More")) {
          disabled = computed(books.loadingProperty() || !books.hasMoreProperty())
          onClick(_ => books.loadMore())
        }
        button("From the start") { onClick(_ => reload(broken = false)) }
        button("Break the server") { onClick(_ => reload(broken = true)) }
      }
      paragraph {
        classes = "demo-result"
        text(computed {
          s"${books.loadedLengthProperty()} of ${books.totalCountProperty().getOrElse("?")}"
        }) {}
      }
      Rendering.afterHydration(reload(broken = false))  // the first page, in the browser
    }

  private def reload(broken: Boolean): Unit =
    BookServer.broken = broken
    books.reload()
// #more

// #remote-table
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
// #remote-table

// #grid
final class GridDemo extends ElementComponent:
  val tagName = "div"

  private val first  = BookQuery(0, 40)
  private val books  = Books.startingWith(first, BookServer.read(first))
  private val chosen = Property(-1)

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-scroll"                            // the grid fills this box
        DataGrid.dataGrid[Book](books) {
          DataGrid.itemWidthPx = 180                    // the least width; cards share a row
          DataGrid.itemHeightPx = 110
          DataGrid.gapPx = 12
          DataGrid.overscanRows = 1
          DataGrid.prefetchItems = 20
          DataGrid.cellRenderer = (book: Book | Null, index: Int) => card(book, index)
          DataGrid.header { paragraph { text("The header scrolls with the cards.") {} } }
          DataGrid.emptyPlaceholder { paragraph { text("No book here.") {} } }
        }
      }
      paragraph {
        classes = "demo-result"
        text(chosen.map(i => if i < 0 then "Choose a card." else s"Card ${i + 1}")) {}
      }
    }

  private def card(book: Book | Null, index: Int)(using AbstractComponent): Unit =
    div {
      classes = "demo-book"
      classIf("is-chosen", chosen.map(_ == index))
      if book == null then text("…") {}                    // not loaded yet
      else
        onClick(_ => chosen.set(index))
        paragraph { classes = "demo-bold"; text(book.title) {} }
        paragraph { text(s"${book.author}, ${book.year}") {} }
    }
// #grid

// #list
final class MessagesDemo extends ElementComponent:
  val tagName = "div"

  private val lines = ListProperty(
    (1 to 2000).map(n => s"Message $n. " + "It says a little more. " * (n % 5 * 4))*
  )

  override def compose(): Unit =
    render(this) {
      var list: VirtualListView[String] = null
      div {
        classes = "demo-scroll"
        list = VirtualListView.virtualList[String](lines) {
          VirtualListView.estimateHeightPx = 48            // until a row has been measured
          VirtualListView.overscanPx = 200                 // drawn beyond the edge
          VirtualListView.cellRenderer = (line: String | Null, index: Int) =>
            div { classes = "demo-line"; text(if line == null then "…" else line) {} }
        }
      }
      div {
        classes = "demo-actions"
        button("Message 1500") { onClick(_ => list.scrollTo(1499)) }
        button("One more") { onClick(_ => lines.add(s"Message ${lines.size + 1}.")) }
      }
      paragraph { classes = "demo-result"; text(computed(s"${lines().size} messages")) {} }
    }
// #list
