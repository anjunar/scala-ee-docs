# Tabs

Tabs show one of several panels. A panel's content is a block like any other, and by default it exists only while its tab is
open.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Panels.scala#imports
import com.anjunar.scalaee.property.{ListProperty, Property, computed}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.control.carousel.Carousel
import com.anjunar.scalaee.ui.control.carousel.Carousel.*
import com.anjunar.scalaee.ui.control.tabs.Tabs.{RenderMode, renderMode, renderMode_=, tab, tabs}
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaPressed, ariaPressed_=}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/tabs "component: ui/tabs")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Panels.scala#tabs
final class TabsDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      val unread = Property(2)
      val shown  = tabs {
        tab("Overview") {
          paragraph { text("A tab's block is composed when the tab is opened.") {} }
        }
        tab(unread.map(n => s"Messages ($n)")) {           // a title that follows a holder
          button("Read one") { onClick(_ => unread.modify(n => math.max(0, n - 1))) }
        }
        tab("Counter") { child(new CounterDemo) {} }
      }
      div {
        classes = "demo-actions"
        button("Back to the overview") { onClick(_ => shown.setSelectedIndex(0)) }
      }
      paragraph {
        classes = "demo-result"
        text(shown.selectedIndexProperty.map(index => s"tab $index is open")) {}
      }
    }
```

`tab(title) { … }` adds a tab. The title is a text, a [message](i18n.md) or a holder of either. `tabs` answers the component;
its `selectedIndexProperty` says which tab is open, and `setSelectedIndex` opens another.

## What happens to a closed tab

Press the counter's button above, look at another tab, and come back: the counter starts again at zero. The closed panel was
disposed, with everything it [owned](components.md). That is right most of the time. A closed tab costs nothing, and an open
one starts with what is true now.

To keep the panels, say so:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/tabs#what-happens-to-a-closed-tab "component: ui/kept-tabs")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Panels.scala#kept
final class KeptTabsDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      tabs {
        renderMode = RenderMode.KeepMountedHidden    // every tab is composed once, and stays
        tab("Left") { child(new CounterDemo) {} }
        tab("Right") { child(new CounterDemo) {} }
      }
    }
```

| `renderMode` | A closed tab | Use it for |
|---|---|---|
| `RenderMode.ActiveOnly` | does not exist | the default |
| `RenderMode.KeepMountedHidden` | is hidden, and lives on | forms half filled in, scroll positions, a video that goes on |

With the second mode, every panel is composed when the page is. If only the values must survive, hold them outside the tabs
and keep the default.

## Tabs and the address

A click on a tab changes the tab and not the address. To let a link lead to a tab, read the address in the
[route](router.md), as `context.queryParams.get("tab")`, and give the page the index for `selectedIndex`. The setting also
takes a holder, and then follows it.

When the tabs are pages of their own, with data of their own, routes with links are the better tool: the browser's back button
works, and each page loads what it needs.

## Keys

The arrow keys open the tab beside, Home and End the first and the last. The tabs are one stop of the Tab key, and the next one
leads into the panel.

<!-- pages: written by docsSync -->

---

[← Calendar](calendar.md) · [Contents](../../SUMMARY.md) · [Carousel →](carousel.md)
