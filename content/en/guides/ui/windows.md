# Windows and notifications

Windows, menus and messages stand above the page. They are opened from anywhere below a `viewport`, which draws them.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Windows.scala#imports
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.StyleDsl.*
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.statement.when
import com.anjunar.scalaee.ui.viewport.{Overlay, Viewport}
import com.anjunar.scalaee.ui.viewport.Viewport.{NotificationKind, WindowCloseBehavior, WindowConf, WindowPlacement}
```

</details>

The artifact is `scala-ee-ui-browser-viewport`. An application has one `viewport { … }` around everything it shows. It
renders its block, and above it a layer each for windows, overlays and notifications. A component finds its viewport through
the tree, so `Viewport.notify` works in any handler below it, and two trees on one page do not meet.

## Notifications

[▶ Live example](https://docs.anjunar.com/en/guides/ui/windows#notifications "component: ui/notifications")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Windows.scala#notifications
final class NotificationsDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        NotificationKind.values.foreach { kind =>
          button(kind.toString) {
            onClick(_ => Viewport.notify(s"This is what $kind looks like.", kind, durationMs = 4000))
          }
        }
      }
    }
```

`Viewport.notify(message, kind, durationMs)` shows a message for three seconds, or for as long as you say. The message is a
text, a [message](i18n.md) or a holder of either. The call answers a `NotificationConf`, and `Viewport.closeNotification`
ends it early.

| Kind | For |
|---|---|
| `Info` | something to know. The default |
| `Success` | what the visitor started has worked |
| `Warning` | it worked, with a reservation |
| `Error` | it did not work |

A notification goes away by itself, so it must not be the only place that says something important. What went wrong with a
form belongs next to the [field](forms.md).

## Windows

[▶ Live example](https://docs.anjunar.com/en/guides/ui/windows#windows "component: ui/window")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Windows.scala#window
final class WindowDemo extends ElementComponent:
  val tagName = "div"

  private val agreed = Property(0)

  private val terms: WindowConf =
    WindowConf("Terms", widthPx = 420, placement = WindowPlacement.Centered, autoHeight = true) {
      div {
        classes = "demo-window"
        paragraph { text("The page below stays as it is.") {} }
        button("Agree") {
          onClick { _ =>
            agreed.modify(_ + 1)
            Viewport.closeWindow(terms)
          }
        }
      }
    }

  override def compose(): Unit =
    // the window goes when this component goes
    own(Subscription.onClose(Viewport.closeWindow(terms)))
    render(this) {
      div {
        classes = "demo-actions"
        button("Open a window") { onClick(_ => Viewport.addWindow(terms)) }
      }
      paragraph { classes = "demo-result"; text(agreed.map(n => s"agreed $n times")) {} }
    }
```

A window has a title bar it is moved by, edges it is resized by, and a close button. The one touched last is in front. On a
narrow screen a window becomes a sheet that fills the width.

| Field of `WindowConf` | Default | Meaning |
|---|---|---|
| `title` | | the text of the title bar. `conf.title = holder` makes it follow a holder |
| `widthPx`, `heightPx` | 520, 360 | the size it opens with; it never leaves the viewport |
| `autoHeight` | `false` | the height follows the content, and the window is not resized by hand |
| `resizable` | `true` | whether the edges move |
| `placement` | `Cascaded` | `Cascaded` next to the one before, `Centered` in the middle |
| `mobileSheet` | `true` | whether it becomes a sheet on a narrow screen |
| `closeBehavior` | `Remove` | what the close button does: `Remove` disposes the content, `Hide` keeps it |
| `onClose`, `onClick` | | called with the window |

`Viewport.addWindow(title, widthPx, heightPx) { … }` is the short form.

The window belongs to the viewport and not to the component that opened it. Two things follow. Its content finds what is
provided at the viewport or above it, such as the router and the [services](cdi.md), and not what a component in between
provides. And it stays open when its opener goes away, unless the opener closes it, as the first line of `compose` does here.

## A window that keeps its state

A window that is removed forgets what was in it. With `WindowCloseBehavior.Hide` it is only hidden:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/windows#a-window-that-keeps-its-state "component: ui/kept-window")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Windows.scala#kept
final class KeptWindowDemo extends ElementComponent:
  val tagName = "div"

  private val notes: WindowConf =             // closing it hides it, and keeps what is in it
    WindowConf("Notes", widthPx = 400, closeBehavior = WindowCloseBehavior.Hide) {
      div { classes = "demo-window"; child(new CounterDemo) {} }
    }

  override def compose(): Unit =
    own(Subscription.onClose(Viewport.closeWindow(notes)))
    render(this) {
      div {
        classes = "demo-actions"
        button("Show the notes") { onClick(_ => Viewport.addWindow(notes)) }
        button("Hide them") { onClick(_ => Viewport.hideWindow(notes)) }
      }
    }
```

Count up, close the window, and open it again.

| Function | Does |
|---|---|
| `addWindow(window)` | opens it; one that is hidden or closed comes back |
| `hideWindow(window)`, `showWindow(window)` | hides and shows, and keeps the content |
| `closeWindow(window)` | removes it, and disposes the content |
| `touchWindow(window)` | brings it to the front |
| `isActive(window)` | whether it is in front |
| `repositionWindow(window)` | puts a centred window back into the middle |

## Overlays

A menu, a list of suggestions, a date picker: something that opens next to an element, above everything around it, and is
cut off by nothing.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/windows#overlays "component: ui/overlay")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Windows.scala#overlay
final class OverlayDemo extends ElementComponent:
  val tagName = "div"

  private val open = Property(false)

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button(open.map(if _ then "Close the menu" else "Open a menu")) {
          onClick(_ => open.modify(!_))
          when(open) {                             // the overlay lives as long as this block
            Overlay.overlay(220) {                     // 220 px wide, anchored to the button
              div {
                classes = "demo-menu"
                Seq("Rename", "Duplicate", "Delete").foreach { action =>
                  button(action) { onClick { _ => Viewport.notify(action); open.set(false) } }
                }
              }
            }
          }
        }
      }
    }
```

`Overlay.overlay { … }` stands in the block of the element it belongs to, and renders in the viewport's layer. It follows
its anchor when the page scrolls, opens upwards where there is no room below, and is as wide as its anchor unless a width
is given. It lives as long as the block it stands in, so `when(open)` is all that opens and closes it. The
[combo box](combo-box.md) is built this way.

## On the server

The server renders the viewport and the page in it. Windows, overlays and notifications come from handlers, and handlers
only run in a browser.

<!-- pages: written by docsSync -->

---

[← Rendering on the server](rendering.md) · [Contents](../../SUMMARY.md) · [Styles →](styling.md)
