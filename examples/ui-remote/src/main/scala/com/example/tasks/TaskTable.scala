package com.example.tasks

import com.anjunar.scalaee.ui.control.data.{RemoteListProperty, RemoteLoader, RemotePage, RemoteSort}
import com.anjunar.scalaee.ui.control.table.TableColumn.{cellValueFactory, cellValueFactory_=, column, prefWidth, prefWidth_=, sortKey, sortKey_=, sortable, sortable_=}
import com.anjunar.scalaee.ui.control.table.TableView.tableView
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.TextComponent.text

import scala.concurrent.Future

// #table
final case class Rows(from: Int, count: Int, sorting: Seq[RemoteSort] = Nil)

/** Every task there is, a hundred thousand as well as ten: the page has the rows that are seen and a few around them. */
final class TaskTable(tasks: Tasks) extends ElementComponent:
  val tagName = "section"

  private def read(rows: Rows): Future[RemotePage[Task, Rows]] = Future {
    val (found, total) = tasks.part(rows.from, rows.count, byTitle = rows.sorting.headOption.map(_.ascending))
    RemotePage(found, offset = Some(rows.from), totalCount = Some(total))
  }(using TaskPages.reading)                                        // not the page's thread, on which this would be a handler

  override def compose(): Unit =
    val rows = new RemoteListProperty[Task, Rows](
      RemoteLoader(read),
      Rows(from = 0, count = 50),
      executionContext = environment.executionContext,              // the page's thread, for what has been read
      sortUpdater = Some((rows, sorting) => rows.copy(sorting = sorting)),
      rangeQueryUpdater = Some((rows, from, count) => rows.copy(from = from, count = count))
    )
    render(this) {
      heading(1) { text("All tasks") {} }
      div {
        classes = "table"                                           // it has a height: without one the table would grow with its rows
        tableView(rows) {
          column[Task, String]("Title") { prefWidth = 380; sortable = true; sortKey = "title"; cellValueFactory = _.value.title }
          column[Task, Boolean]("Done") { prefWidth = 100; cellValueFactory = _.value.done }
        }
      }
    }
// #table
