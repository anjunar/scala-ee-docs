# Layout

Boxes below each other, boxes beside each other, and a panel that slides in. Everything else about the arrangement of a
page is CSS.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Layout.scala#imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaExpanded, ariaExpanded_=, ariaLabel, ariaLabel_=}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.Drawer
import com.anjunar.scalaee.ui.html.Drawer.{drawer, drawerContent, drawerNavigation, drawerWidth, drawerWidth_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.HBox.hbox
import com.anjunar.scalaee.ui.html.Nav.nav
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.StyleDsl.*
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.VBox.vbox
```

</details>

## VBox and HBox

`vbox` puts its children below each other, `hbox` beside each other. Both are flex boxes, so `gap`, `alignItems` and
`justifyContent` arrange what is inside:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/layout#vbox-and-hbox "component: ui/boxes")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Layout.scala#boxes
final class BoxesDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      vbox {                                             // children below each other
        style { gap = "12px" }
        hbox {                                           // children beside each other
          style { gap = "12px"; alignItems = "center" }
          tile("one")
          tile("two")
          tile("three")
        }
        tile("below")
      }
    }

  private def tile(name: String)(using AbstractComponent): Unit =
    div { classes = "demo-tile"; text(name) {} }
```

| Factory | Element | Class | Display |
|---|---|---|---|
| `vbox` | `div` | `ui-vbox` | flex, column |
| `hbox` | `div` | `ui-hbox` | flex, row |
| `div` | `div` | none | as its styles say |

A page's grid, its breakpoints and its spacing belong in the stylesheet, under classes of your own. Use `style { … }` for
what only the running page knows, such as a measured width.

Choose the element by its meaning where there is one: `nav`, `main`, `section`, `header` and `footer` are boxes as well,
and they tell a screen reader what they are. They take the same styles.

## Drawer

A drawer holds a panel beside the content and slides it in from the start or the end side. It closes on Escape and on a
click beside it:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/layout#drawer "component: ui/drawer")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Layout.scala#drawer
final class DrawerDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      classes = "demo-stage"
      drawer {
        val panel = summon[Drawer]
        drawerWidth = "220px"
        drawerNavigation {                               // what slides in
          nav {
            classes = "demo-stack"
            ariaLabel = "Rooms"
            Seq("Kitchen", "Library", "Garden").foreach { room =>
              button(room) { onClick(_ => panel.openProperty.set(false)) }
            }
          }
        }
        drawerContent {                                  // what it slides over
          div {
            classes = "demo-stack"
            button("Rooms") {
              ariaExpanded = panel.openProperty
              onClick(_ => Drawer.toggle())
            }
            paragraph { text("The page below the drawer.") {} }
          }
        }
      }
    }
```

| Setter | Default | Meaning |
|---|---|---|
| `open` | `false` | whether the panel is in; `drawer.openProperty` is the holder |
| `side` | `Side.Start` | `Side.End` puts the panel on the other side |
| `drawerWidth` | `280px` | the panel's width, at most 92 % of the window |
| `closeOnScrimClickProperty` | `true` | whether a click on the content closes the panel |
| `Drawer.toggle()` | | opens a closed drawer and closes an open one |

`drawerNavigation { … }` and `drawerContent { … }` fill its two sides; each may be called more than once and adds to what is
there. The panel takes the height of the drawer's own box, so give that a height, or make the drawer the page's frame.

## Scrolling and sizes

The [viewport](windows.md) at the root of an application scrolls the page and holds windows and notifications above it. The
collections, [table](table.md), [grid](data-grid.md) and [list](virtual-list.md), bring a scroll area of their own and
need a height, either fixed or from the box around them.

<!-- pages: written by docsSync -->

---

[← Events and buttons](events.md) · [Contents](../../SUMMARY.md) · [Images →](images.md)
