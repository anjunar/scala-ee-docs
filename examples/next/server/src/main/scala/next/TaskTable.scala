package next

import scala.concurrent.{ExecutionContext, Future}

import com.anjunar.scalaee.orm.{Database, Session, asc, desc}
import com.anjunar.scalaee.ui.control.data.{RemoteListProperty, RemoteLoader, RemotePage, RemoteSort}
import com.anjunar.scalaee.ui.control.table.TableColumn.{cellValueFactory, cellValueFactory_=, column, prefWidth, prefWidth_=, sortKey, sortKey_=, sortable, sortable_=}
import com.anjunar.scalaee.ui.control.table.TableView.tableView
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.StyleDsl.{display, display_=, height, height_=, style}

// #table
final case class Rows(from: Int, count: Int, sorting: Seq[RemoteSort] = Nil)

/** Every task there is, a hundred thousand as well as ten: the page has the rows that are seen and a few around them. */
final class TaskTable(database: Database, reading: ExecutionContext)(using page: ExecutionContext) extends ElementComponent:
  val tagName = "section"

  private def read(rows: Rows): Future[RemotePage[Task, Rows]] = Future {
    database.readOnlySession {
      val query  = Session.current.query[Task]
      val sorted = rows.sorting.headOption match
        case Some(sort) if sort.ascending => query.orderBy(_.title.asc)
        case Some(_)                      => query.orderBy(_.title.desc)
        case None                         => query.orderBy(_.id.asc)
      RemotePage(sorted.offset(rows.from).limit(rows.count).list, offset = Some(rows.from), totalCount = Some(query.count.toInt))
    }
  }(using reading)                                                  // threads of the application's, not the page's

  private val tasks = new RemoteListProperty[Task, Rows](
    RemoteLoader(read),
    Rows(from = 0, count = 50),
    executionContext = page,
    sortUpdater = Some((rows, sorting) => rows.copy(sorting = sorting)),
    rangeQueryUpdater = Some((rows, from, count) => rows.copy(from = from, count = count))
  )

  override def compose(): Unit =
    render(this) {
      div {
        style { height = "480px"; display = "flex" }                // without a height it would grow with its rows
        tableView(tasks) {
          column[Task, String]("Title") { prefWidth = 400; sortable = true; sortKey = "title"; cellValueFactory = _.value.title }
          column[Task, Boolean]("Done") { prefWidth = 100; cellValueFactory = _.value.done }
        }
      }
    }
// #table
