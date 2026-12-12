# JavaFX

The kernel that runs a page also runs a desktop application. Components, holders, statements and their lifetime are the same;
the elements are JavaFX's nodes and controls.

## The build

```sbt src=guides/build.sbt#ui-javafx
// OpenJFX has an artifact for each system: win, linux, linux-aarch64, mac, mac-aarch64.
val openJfxPlatform = sys.props("os.name").toLowerCase match {
  case os if os.contains("win") => "win"
  case os if os.contains("mac") => if (sys.props("os.arch") == "aarch64") "mac-aarch64" else "mac"
  case _                        => if (sys.props("os.arch") == "aarch64") "linux-aarch64" else "linux"
}

lazy val uiJavafx = project
  .in(file("ui-javafx"))
  .settings(
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-javafx-controls").excludeAll(ExclusionRule("org.openjfx")), // named below instead
      munit
    ),
    libraryDependencies ++= Seq("base", "graphics", "controls").map { module =>
      ("org.openjfx" % s"javafx-$module" % "25.0.5.1").classifier(openJfxPlatform)
    },
    Compile / run / fork         := true,                          // JavaFX starts once in a JVM
    Compile / run / javaOptions  += "--enable-native-access=ALL-UNNAMED",
    Compile / run / mainClass    := Some("guides.desktop.ShelfMain")
  )
```

JavaFX needs JDK 23 or later. Its native parts are separate artifacts for each system, and a build names the one it runs on.

| Module | What it holds |
|---|---|
| `scala-ee-ui-javafx` | the nodes, layout, shapes, windows and popups |
| `scala-ee-ui-javafx-controls` | buttons, inputs, lists, tables, trees, menus, dialogs |
| `scala-ee-ui-javafx-richtext` | a code editor with highlighting, search and undo |
| `scala-ee-ui-javafx-terminal` | a terminal, for programs that expect one |

## A component

<details><summary>Imports</summary>

```scala src=guides/ui-javafx/src/main/scala/guides/desktop/Counter.scala#counter-imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.component.AbstractCustomComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.javafx.component.FxRuntime
import com.anjunar.scalaee.ui.javafx.control.button.Button.button
import com.anjunar.scalaee.ui.javafx.control.text.Label.label
import com.anjunar.scalaee.ui.javafx.dsl.EventDsl.onAction
import com.anjunar.scalaee.ui.javafx.dsl.LayoutDsl.spacing
import com.anjunar.scalaee.ui.javafx.layout.VBox.vbox
```

</details>

```scala src=guides/ui-javafx/src/main/scala/guides/desktop/Counter.scala#counter
final class Counter extends AbstractCustomComponent:

  private val count = Property(0)

  override def compose(): Unit =
    render(this) {
      vbox {
        spacing = 12
        label(count.map(n => s"Count: $n")) {}
        button("Increment") { onAction(_ => count.set(count.get + 1)) }
      }
    }

object CounterMain:
  def main(args: Array[String]): Unit =
    FxRuntime.launch("Counter", width = 360, height = 200, args = args)(new Counter)
```

Beside the [counter of the browser](state.md), three things are different: the imports, `label` for `text`, and `onAction` for
`onClick`. The component extends `AbstractCustomComponent`, which has no node of its own; its content stands where it is
placed.

`FxRuntime.launch` starts the toolkit, opens the first window and returns when the last one has closed. JavaFX allows it once in
a JVM.

## One model for two views

State that names no widget belongs to no platform:

```scala src=guides/ui-javafx/src/main/scala/guides/desktop/Shelf.scala#model
final class Book(name: String, writer: String, val year: Int):
  val title  = Property(name)
  val author = Property(writer)
  val read   = Property(false)

/** What both views show: no type of JavaFX and none of the browser. */
final class Shelf(books: Book*):
  val all    = ListProperty[Book](books*)
  val word   = Property("")
  val chosen = Property(Option.empty[Book])

  val found: ReadOnlyProperty[Vector[Book]] = computed {
    val sought = word().trim.toLowerCase
    def words(book: Book) = s"${book.title()} ${book.author()}".toLowerCase
    all().snapshot.filter(book => words(book).contains(sought))
  }
  val unread: ReadOnlyProperty[Int] = computed(all().snapshot.count(book => !book.read()))

  def add(title: String): Unit =
    if title.trim.nonEmpty then all.add(Book(title.trim, "unknown", 2026))

  def removeChosen(): Unit =
    chosen.get.foreach(all.remove)
    chosen.set(None)
```

Put such a class into a module that both sides depend on, compiled for the JVM and for Scala.js. It is tested without a toolkit
and without a browser:

```scala src=guides/ui-javafx/src/test/scala/guides/desktop/ShelfSuite.scala#model-test
val shelf = Shelf(Book("The Hobbit", "J. R. R. Tolkien", 1937), Book("Siddhartha", "Hermann Hesse", 1922))
shelf.word.set("hesse")
assertEquals(shelf.found.get.map(_.title.get), Vector("Siddhartha"))
shelf.found.get.head.read.set(true)
assertEquals(shelf.unread.get, 1)
```

The views stay two. A window with a menu is not a page with links, and each follows the habits of its platform.

## A window

<details><summary>Imports</summary>

```scala src=guides/ui-javafx/src/main/scala/guides/desktop/ShelfView.scala#view-imports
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
```

</details>

```scala src=guides/ui-javafx/src/main/scala/guides/desktop/ShelfView.scala#view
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
```

* `textField(shelf.word)` binds both ways: typing writes the holder, and the holder writes the field. Labels and settings take
  a holder too and follow it.
* An `Action` is a label, a key, and whether it can be used now. The menu and the button show the same one, and are disabled
  together.
* `borderPane` has places, and each takes its content in a block: `top`, `center`, `bottom`, `left`, `right`.
* `tableView` is JavaFX's. It draws the rows in sight and sorts by itself, by `sortBy`. A cell is a block, as
  everywhere; for a hundred thousand rows of plain text, `textColumn` is lighter.

`foreach`, `when`, `whenElse` and `dynamic` come from `com.anjunar.scalaee.ui.javafx.statement`. They work as the
[statements](statements.md) of the browser do, and take JavaFX's observable values and lists as well.

## Windows and dialogs

The two functions at the end of the view open a dialog and a second window. Both belong to the component that opens them and
close with it. They take over the stylesheets of its window.

| Call | What it opens |
|---|---|
| `FxRuntime.openStage(title, …) { … }` | a window. `modality` blocks the others, `stageStyle` sets its frame |
| `alert(kind, title)` | a message, or a question with buttons |
| `textInputDialog`, `choiceDialog` | a question for a text, or for one of several values |
| `dialog[R](title) { … }` | your own content, with a result of the type `R` |
| `popover { … }`, `contextMenu { … }` | content at a node |

`onResult` gets an `Option`: `None` when the visitor cancelled. The program goes on while a dialog is open, so put what depends
on the answer into that handler. `onWindowCloseRequest(() => …)` is asked before a window closes, and may refuse.

## The FX thread

JavaFX allows changes on one thread only, and the components check it: a change from another thread is an error that names the
setter. Handlers are on the right thread already. For work elsewhere:

```scala src=guides/ui-javafx/src/main/scala/guides/desktop/Loading.scala#loading
final class LineCount(file: Path) extends AbstractCustomComponent:

  private val status = Property("Not counted yet.")

  override def compose(): Unit =
    render(this) {
      vbox {
        button("Count the lines") { onAction(_ => count()) }
        label(status) {}
      }
    }

  private def count(): Unit =
    status.set("Counting …")
    Future(Files.lines(file).count())(using ExecutionContext.global)  // not on the FX thread
      .onComplete {                                                   // back on it
        case Success(lines) => status.set(s"$lines lines")
        case Failure(error) => status.set(error.getMessage)
      }(using environment.executionContext)
```

The work runs on another thread, and the last step on `environment.executionContext`, which is the FX thread. Calls of a
[server](server-calls.md) come back there by themselves: `Calls` works here as it does in a page.

## Styles

A window takes stylesheets in JavaFX's own CSS. `classes = "status"` sets the style classes, `pseudoClass("done", task.done)`
a state that a holder decides, and the settings of `RegionDsl` and `NodeDsl`, such as `padding` and `opacity`, what belongs to
one node alone.

## JavaFX's own properties

JavaFX has properties too, and libraries use them. Scala EE Property bridges both ways:

| Call | Gives |
|---|---|
| `holder.asObservable` | an `ObservableValue` to pass to JavaFX |
| `property.asFxProperty` | a JavaFX property that reads and writes the holder, as the selection of the table does |
| `list.asObservableList` | an `ObservableList` that follows the list |

The bridge needs the component that it ends with. `import com.anjunar.scalaee.ui.javafx.fx.FxBridgeScope.given` takes the one in
scope.

The node of a component is `component.node`, for everything that the DSL does not name.

## A native image

The modules use no reflection of their own, so they need no configuration in a GraalVM native image. JavaFX itself has to be linked
into it, which takes a GraalVM distribution that brings JavaFX's static libraries. A file manager that is built this way shows its
first window after two tenths of a second.

<!-- pages: written by docsSync -->

---

[← Passkeys](webauthn.md) · [Contents](../../SUMMARY.md) · [Moving from scalajs-ui 1.1 →](moving.md)
