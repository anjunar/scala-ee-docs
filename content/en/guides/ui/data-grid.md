# Data grid

The data grid shows cards of one size, as many side by side as fit. Only the rows of cards in sight exist, and a list on the
server is loaded while the visitor scrolls.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Remote.scala#imports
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
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/data-grid "component: ui/grid")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Remote.scala#grid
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
```

`cellRenderer` draws a card. It gets `null` for a card that has not been loaded yet: draw its frame, so the page does not move
when the content comes. `Books.startingWith` is the [remote list](remote-data.md#with-the-page-from-the-server) with its first
page; a `ListProperty` goes as well.

The grid fills its box, so the box needs a height. With the import `DataGrid.*`, the settings stand there without their prefix.
Here they keep it, because the file also uses a table, whose settings have the same names.

| Setting | Meaning |
|---|---|
| `itemWidthPx` | the least width of a card, 320. The cards of a row share what is left |
| `itemHeightPx` | the height of every card, 220 |
| `gapPx` | the space between them, 16 |
| `overscanRows` | rows drawn beyond the edge, 2 |
| `prefetchItems` | items loaded ahead of the visitor |
| `header`, `toolbar` | content that scrolls with the cards, and content that stays above them |
| `loadingPlaceholder`, `emptyPlaceholder` | what stands there while the first page loads, and when there is nothing |
| `paging`, `pageSize` | pages in place of scrolling |
| `crawlable`, `crawlId` | [the position in a cookie](table.md#scrolling-and-pages) |

`scrollTo(index)` brings a card into sight, and `refresh()` draws all of them again.

The grid has no selection. The example holds the chosen index itself and lets each card follow it.

If all cards fit on the page, CSS does the work: a `div` with `display: grid` and a [`foreach`](statements.md). It needs neither
a fixed height nor a box that scrolls.

<!-- pages: written by docsSync -->

---

[← Editing in a table](table-editing.md) · [Contents](../../SUMMARY.md) · [Virtual list →](virtual-list.md)
