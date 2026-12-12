package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.control.table.{TableCell, TableTextFieldCell}
import com.anjunar.scalaee.ui.control.table.TableColumn.*
import com.anjunar.scalaee.ui.control.table.TableView.*
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
// #imports

// #editing
final class Reading(name: String, done: Boolean, on: String, stars: Int, part: Double):
  val title    = Property(name)
  val finished = Property(done)
  val shelf    = Property(on)
  val rating   = Property(stars)
  val progress = Property(part)

final class EditingDemo extends ElementComponent:
  val tagName = "div"

  private val shelves  = ListProperty("Backlog", "Reading", "Archive")
  private val last     = Property("Nothing changed yet.")
  private val readings = ListProperty(
    Reading("The Hobbit", true, "Archive", 5, 1.0),
    Reading("Nineteen Eighty-Four", false, "Reading", 4, 0.42),
    Reading("Siddhartha", false, "Backlog", 3, 0.0)
  )

  override def compose(): Unit =
    render(this) {
      tableView[Reading](readings) {
        fixedHeight = 230
        rowHeight = 44
        editable = true
        column[Reading, String]("Title") {
          prefWidth = 220
          cellValueFactory = _.value.title            // the holder the cell shows and writes
          textFieldCell(TableTextFieldCell.BlurPolicy.Commit)
          onEditCommit(event => last.set(s"${event.oldValue} is now ${event.newValue}"))
        }
        column[Reading, Boolean]("Finished") {
          prefWidth = 100
          cellValueFactory = _.value.finished
          checkBoxCell
        }
        column[Reading, String]("Shelf") {
          prefWidth = 140
          cellValueFactory = _.value.shelf
          choiceBoxCell(shelves)
        }
        column[Reading, Int]("Rating") {
          prefWidth = 100
          cellValueFactory = _.value.rating
          convertingTextFieldCell(entered =>
            entered.toIntOption.filter(1 to 5 contains _).toRight("1 to 5")
          )
        }
        column[Reading, Double]("Progress") {
          prefWidth = 130
          cellValueFactory = _.value.progress
          progressBarCell                                  // shows, and does not edit
        }
      }
      paragraph { classes = "demo-result"; text(last) {} }
    }
// #editing

// #own-cell
final class Task(val name: String, votes: Int):
  val priority = Property(votes)

/** A cell of your own: a number with a button on each side. */
final class StepperCell extends TableCell[Task, Int]:
  override protected def renderContent(using AbstractComponent): Unit =
    button("−") { onClick(_ => step(-1)) }
    text(itemProperty.map(value => s" $value ")) {}     // Int | Null: an empty cell has none
    button("+") { onClick(_ => step(1)) }

  private def step(by: Int): Unit =
    val table = tableView
    if table != null && table.edit(indexProperty.get, tableColumn) then
      table.commitEdit(itemProperty.get.asInstanceOf[Int] + by)

final class OwnCellDemo extends ElementComponent:
  val tagName = "div"

  private val tasks = ListProperty(Task("Write the page", 3), Task("Draw the picture", 1))

  override def compose(): Unit =
    render(this) {
      tableView[Task](tasks) {
        fixedHeight = 180
        rowHeight = 48
        editable = true
        column[Task, String]("Task") { prefWidth = 220; cell(task => text(task.name) {}) }
        column[Task, Int]("Priority") {
          prefWidth = 160
          cellValueFactory = _.value.priority
          cellFactory = _ => new StepperCell
          editCommitHandler { event =>                     // writes instead of the table
            event.rowValue.priority.set(event.newValue.max(0).min(9))
          }
        }
      }
    }
// #own-cell
