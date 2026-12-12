# Virtual list

The virtual list shows entries of different heights below each other: messages, comments, a log. Only those in sight exist, and
each is measured when it appears.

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

[▶ Live example](https://docs.anjunar.com/en/guides/ui/virtual-list "component: ui/messages")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Remote.scala#list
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
```

`cellRenderer` draws an entry. Like the one of the [data grid](data-grid.md), it gets `null` where a
[remote list](remote-data.md) has not loaded the entry yet.

The list cannot know the height of what it has not drawn. It takes `estimateHeightPx` until it does, and corrects the scroll
bar as it learns more. A good guess keeps the bar calm, so use the usual height of an entry. When an entry changes its height
later, because a picture has loaded or a text was opened, it is measured again.

| Setting | Meaning |
|---|---|
| `estimateHeightPx` | the height of an entry not yet measured, 44 |
| `overscanPx` | how far beyond the edge entries are drawn, 240 |
| `prefetchItems` | entries loaded ahead of the visitor |
| `header { … }` | content above the entries that scrolls with them |
| `paging`, `pageSize` | pages in place of scrolling |
| `crawlable`, `crawlId` | [the position in a cookie](table.md#scrolling-and-pages) |

`scrollTo(index)` brings an entry into sight, and `refresh()` draws those in sight again.

The list fills its box, so the box needs a height.

An entry leaves the tree when it is out of sight, and its state goes with it. Keep in the model what must last, such as which
entries are open.

If all entries have the same height and several values, the [table](table.md) is the better choice; for a few dozen entries,
[`foreach`](statements.md) is.

<!-- pages: written by docsSync -->

---

[← Data grid](data-grid.md) · [Contents](../../SUMMARY.md) · [Calling the server →](server-calls.md)
