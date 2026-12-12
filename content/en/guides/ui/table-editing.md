# Editing in a table

A cell of a [table](table.md) can be changed where it stands. The table has an editor for texts, numbers, choices and
check boxes, and takes one of your own.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Editing.scala#imports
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
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/table-editing "component: ui/editing")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Editing.scala#editing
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
```

Double-click a cell, or press Enter on it. Enter writes the value and Escape takes it back. A rating of 9 is refused: the
message stands in the cell, and the old value remains.

Three things make a cell editable:

1. `editable = true` at the table. A column says `columnEditable = false` if it is not meant, and `rowDisabled` protects rows.
2. `cellValueFactory`, which names the [holder](state.md) with the value. The table writes there, and everything that shows
   the holder follows.
3. An editor.

| Editor | Type | Notes |
|---|---|---|
| `textFieldCell()` | `String` | |
| `convertingTextFieldCell(parser, formatter)` | any | the parser answers `Right(value)`, or `Left` with a message |
| `checkBoxCell` | `Boolean` | one click is enough |
| `choiceBoxCell(items, converter, identityBy)` | any | a native select over a `ListProperty` |
| `progressBarCell` | `Double` from 0 to 1 | shows, and does not edit |

## When the focus leaves

The two text editors take a `BlurPolicy`:

| `TableTextFieldCell.BlurPolicy` | The visitor clicks elsewhere |
|---|---|
| `Keep` | the editor stays open. The default |
| `Commit` | the value is written, if it is valid |
| `Cancel` | the old value stays |

Only one cell is edited at a time. Opening a second editor closes the first, and a value that was not written by then is gone.

## Saving

| Handler of a column | Called |
|---|---|
| `onEditStart` | when the editor opens |
| `editCommitHandler` | in place of writing: you decide what happens |
| `onEditCommit` | after a value was written |
| `onEditCancel` | after the visitor gave up, or the row went away. `event.reason` says which |

An event has `rowValue`, `oldValue` and `newValue`. Use `onEditCommit` to tell the server about a change that the table
already shows. Use `editCommitHandler` when the server has to agree first, and set the holder when it has.

From code, `table.edit(row, column)` opens an editor, `commitEdit()` and `cancelEdit()` end it, and `editingProperty` says
whether one is open.

## A cell of your own

[▶ Live example](https://docs.anjunar.com/en/guides/ui/table-editing#a-cell-of-your-own "component: ui/own-cell")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Editing.scala#own-cell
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
```

A `TableCell` draws itself in `renderContent`. It has holders for what it needs: `itemProperty`, `indexProperty`,
`editingProperty`, `selectedProperty`, `focusedProperty` and `disabledProperty`. The same cell may get another row's value
later, so build it on the holders and do not read the value once.

`table.edit` and `commitEdit` take the change through the table. Its handlers then hear of it, a disabled row stays as it is,
and `editCommitHandler` can keep the number between 0 and 9.

For a form over a whole record, a [window](windows.md) with a [form](forms.md) is easier to use than a wide row of editors, and
it checks the model's constraints.

<!-- pages: written by docsSync -->

---

[← Table](table.md) · [Contents](../../SUMMARY.md) · [Data grid →](data-grid.md)
