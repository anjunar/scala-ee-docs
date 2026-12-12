package guides.desktop

// #view-imports
import com.anjunar.scalaee.property.ListProperty
import com.anjunar.scalaee.property.javafx.asFxProperty
import com.anjunar.scalaee.ui.component.AbstractCustomComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.javafx.component.FxRuntime
import com.anjunar.scalaee.ui.javafx.control.Action
import com.anjunar.scalaee.ui.javafx.control.ControlDsl.promptText
import com.anjunar.scalaee.ui.javafx.control.button.Button.button
import com.anjunar.scalaee.ui.javafx.control.container.ToolBar.toolBar
import com.anjunar.scalaee.ui.javafx.control.data.SelectionDsl.bindSelectedItem
import com.anjunar.scalaee.ui.javafx.control.data.TableView.*
import com.anjunar.scalaee.ui.javafx.control.dialog.TextInputDialog.textInputDialog
import com.anjunar.scalaee.ui.javafx.control.menu.Menu.menu
import com.anjunar.scalaee.ui.javafx.control.menu.MenuBar.menuBar
import com.anjunar.scalaee.ui.javafx.control.menu.MenuItem.{menuItem, onMenuAction}
import com.anjunar.scalaee.ui.javafx.control.menu.SeparatorMenuItem.separatorMenuItem
import com.anjunar.scalaee.ui.javafx.control.text.Label.label
import com.anjunar.scalaee.ui.javafx.control.text.TextField.textField
import com.anjunar.scalaee.ui.javafx.dsl.LayoutDsl.spacing
import com.anjunar.scalaee.ui.javafx.dsl.RegionDsl.padding
import com.anjunar.scalaee.ui.javafx.dsl.StyleClassDsl.classes
import com.anjunar.scalaee.ui.javafx.fx.FxBridgeScope.given
import com.anjunar.scalaee.ui.javafx.input.{KeyChord, KeyModifiers}
import com.anjunar.scalaee.ui.javafx.layout.BorderPane.{borderPane, bottom, center, top}
import com.anjunar.scalaee.ui.javafx.layout.VBox.vbox
import com.anjunar.scalaee.ui.javafx.stage.StageComponent.closeWindow
import javafx.geometry.Insets
import javafx.scene.input.KeyCode
// #view-imports

// #view
final class ShelfView(shelf: Shelf) extends AbstractCustomComponent:

  private val rows = ListProperty[Book]()                // what the table follows

  override def compose(): Unit =
    render(this) {
      val keys = KeyChord(KeyCode.N, KeyModifiers.Ctrl)
      val add  = Action("Add a book …", Some(keys))(ask())
      val remove =
        Action.enabled("Remove", shelf.chosen.map(_.nonEmpty))(shelf.removeChosen())

      own(shelf.found.observe(rows.setAll))
      borderPane {
        top {
          vbox {
            menuBar {
              menu("Shelf") {
                menuItem(add)
                menuItem(remove)
                separatorMenuItem()
                menuItem("Close") { onMenuAction(_ => closeWindow()) }
              }
            }
            toolBar {
              textField(shelf.word) { promptText = "Title or author" }
              button(add)
              button(remove)
            }
          }
        }
        center {
          tableView(rows) {
            bindSelectedItem(shelf.chosen.asFxProperty)  // a holder as JavaFX sees one
            placeholder { label("No book of that name.") {} }
            column("Title", sortBy = (book: Book) => book.title.get) { book =>
              label(book.title) {}
            }
            column("Author") { (book: Book) => label(book.author) {} }
            column("Year", sortBy = (book: Book) => book.year) { book =>
              label(book.year.toString) {}
            }
            onRowDoubleClick((book: Book) => details(book))
          }
        }
        bottom {
          label(shelf.unread.map(n => s"$n not read yet")) { classes = "status" }
        }
      }
    }

  // #dialogs
  private def ask(): Unit =
    val dialog = textInputDialog("Add a book") {}(using this)
    dialog.onResult(_.foreach(shelf.add))

  /** A second window, which closes with the first. */
  private def details(book: Book): Unit =
    FxRuntime.openStage(book.title, width = 320, height = 160) {
      vbox {
        spacing = 8
        padding = Insets(16)
        label("Title") {}
        textField(book.title) {}                         // the table follows while one types
        label(book.author.map(name => s"by $name")) {}
      }
    }(using this)
  // #dialogs
// #view

// #main
object ShelfMain:
  def main(args: Array[String]): Unit =
    val css   = getClass.getResource("shelf.css").toExternalForm
    val shelf = Shelf(
      Book("The Hobbit", "J. R. R. Tolkien", 1937),
      Book("Siddhartha", "Hermann Hesse", 1922)
    )
    FxRuntime.launch("Shelf", width = 640, height = 420, stylesheets = Seq(css), args = args) {
      new ShelfView(shelf)
    }
// #main
