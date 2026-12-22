package next

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onKey}
import com.anjunar.scalaee.ui.html.TextComponent.text

final class Keys extends ElementComponent:
  val tagName = "div"

  private val last = Property("")

  override def compose(): Unit =
    render(this) {
      div {
        // #keys
        onKey("ArrowDown", "Ctrl+s") { event =>            // only these keys arrive, and the browser does nothing with them
          last.set(event.details.key)
        }
        on("contextmenu", preventDefault = true) { event =>
          last.set(s"at ${event.details.x}, ${event.details.y}")
        }
        // #keys
        text(last) {}
      }
    }
