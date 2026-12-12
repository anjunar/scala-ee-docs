package guides.ui.demo

// #imports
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
// #imports

// #notifications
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
// #notifications

// #window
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
// #window

// #kept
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
// #kept

// #overlay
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
// #overlay
