# Events and buttons

A handler stands in the block of the element it listens on. It runs in a batch, belongs to the component, and is removed
with it.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Events.scala#imports
import com.anjunar.scalaee.property.{ListProperty, Property, computed}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaPressed, ariaPressed_=, tabIndex, tabIndex_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick, onDoubleClick}
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import org.scalajs.dom
```

</details>

## Buttons

[▶ Live example](https://docs.anjunar.com/en/guides/ui/events#buttons "component: ui/button")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Events.scala#button
final class ButtonDemo extends ElementComponent:
  val tagName = "div"

  private val clicks = Property(0)
  private val bold   = Property(false)

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button("Click me") {
          buttonType("button")         // without it, a button inside a form submits the form
          onClick(_ => clicks.modify(_ + 1))
        }
        button(clicks.map(n => s"Clicked $n times")) {   // a label that follows a holder
          disabled = clicks.map(_ == 0)
          onClick(_ => clicks.set(0))
        }
        button("Bold") {
          buttonType("button")
          ariaPressed = bold                      // a toggle says so to assistive technology
          onClick(_ => bold.modify(!_))
        }
      }
      paragraph {
        classes = "demo-result"
        classIf("demo-bold", bold)
        text("The text the toggle changes.") {}
      }
    }
```

The label is the button's first argument: a string, a [message](i18n.md), or a holder of either. A button that needs an
icon or markup inside passes an empty label and builds its children in the block; give it an `ariaLabel` then, so that it
has a name.

| Setter | Meaning |
|---|---|
| `buttonType("button")` | an ordinary button. HTML's default is `submit`, which sends the form around it |
| `buttonType("submit")` | sends the form; the form's handler is `on("submit")` |
| `disabled = holder` | not clickable while the holder is `true`, and `aria-disabled` says so |
| `label = value` | changes the label from inside the block |
| `ariaPressed = holder` | for a button that switches something on and off |

## Any event

`onClick` and `onDoubleClick` have names of their own. Everything else is `on("…")` with the DOM's event name:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/events#any-event "component: ui/pointer")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Events.scala#events
final class PointerDemo extends ElementComponent:
  val tagName = "div"

  private val last = Property("Move, double-click, or press a key in the box.")

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-pad"
        tabIndex = 0                                   // focusable, so that it receives keys
        on("pointermove") { event =>
          val pointer = event.raw.asInstanceOf[dom.PointerEvent]
          last.set(s"pointer at ${pointer.clientX.toInt}, ${pointer.clientY.toInt}")
        }
        onDoubleClick(_ => last.set("double click"))
        on("keydown") { event =>
          val key = event.raw.asInstanceOf[dom.KeyboardEvent].key
          if key != "Tab" then                           // Tab keeps moving the focus
            event.preventDefault()
            last.set(s"key $key")
        }
        text(last) {}
      }
    }
```

The handler gets a `UiEvent`:

| Member | |
|---|---|
| `preventDefault()` | keeps the browser from doing what it would do |
| `stopPropagation()` | keeps the event from the elements around this one |
| `raw` | the browser's event, to be cast to its type: `dom.KeyboardEvent`, `dom.PointerEvent`, `dom.InputEvent` |

`onWindowKeyDown` listens on the whole window while the component lives, for shortcuts such as Escape. Handlers are only
registered in a browser; a server render passes over them.

## Keys and prevented defaults

> [!NOTE]
> New in Scala EE UI 1.2.

Which keys a handler wants, and whether the browser should do nothing with an event, can be said where the handler is:

```scala src=next/server/src/main/scala/next/Shortcuts.scala#keys
on("keydown", Keys("ArrowDown", "ArrowUp").plain.prevent) { event =>   // these two, and the browser does not scroll
  last.set(event.key)
}
on("contextmenu", EventRule.prevent) { event =>                        // a menu of one's own in place of the browser's
  last.set(s"at ${event.x}, ${event.y}")
}
```

An `EventRule` is a value, and each of its methods returns another one:

| Rule | The handler gets |
|---|---|
| `Keys("Enter", " ")` | these keys only, by the names of `KeyboardEvent.key`. Any other key stays the browser's |
| `PrimaryClick` | a click with the main button and without a modifier, which would ask for a new tab |
| `.plain` | nothing with Ctrl, Alt or Meta, and nothing that a listener further inside has prevented |
| `.ignoreInside(EventRule.Fields)` | nothing from a text field inside the element |
| `.debounce(300.millis)`, `.throttle(100.millis)` | the last of a run once it pauses, or one in each interval |
| `.prevent`, `.stop` | the same events; the browser does not do its default, the elements around do not hear of them |

`UiEvent` says what happened without the browser's own type: `key`, `x`, `y`, `button`, `shift`, `ctrl`, `alt`, `meta`, `value`,
`checked`.

In a page of [Scala EE Remote](remote.md) this is the only way to prevent a default: its handlers run on the server, when the
browser has long acted.

## An action that takes time

A click that calls the server shows that it is under way, refuses a second click, and reports the end:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/events#an-action-that-takes-time "component: ui/save")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Events.scala#async
final class SaveDemo extends ElementComponent:
  val tagName = "div"

  private val saving = Property(false)
  private val result = Property("Not saved yet.")

  override def compose(): Unit =
    given ExecutionContext = environment.executionContext // the UI thread, in a batch
    render(this) {
      div {
        classes = "demo-actions"
        button(saving.map(if _ then "Saving…" else "Save")) {
          disabled = saving                   // no second click while the first is under way
          onClick { _ =>
            saving.set(true)
            save().onComplete { outcome =>
              saving.set(false)
              result.set(outcome match
                case Success(number) => s"Saved as number $number."
                case Failure(error)  => s"Not saved: ${error.getMessage}"
              )
            }
          }
        }
      }
      paragraph { classes = "demo-result"; text(result) {} }
    }
```

`save()` stands for the call and answers a `Future[Int]`. `environment.executionContext` continues on the UI thread, in a
batch, and sends an exception to the root's error handler; a `Future` on the global execution context does neither. With
the REST module the call is also cancelled when the component goes, see [Calling the server](server-calls.md).

## Say what happened

After a click something should visibly change: the button's state, a text beside it, a
[notification](windows.md#notifications), another page. A handler that only writes to the console looks broken to the one
who clicked.

<!-- pages: written by docsSync -->

---

[← Elements](elements.md) · [Contents](../../SUMMARY.md) · [Layout →](layout.md)
