package next

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.browser.{EventRule, Keys}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.ui.html.TextComponent.text

final class Shortcuts extends ElementComponent:
  val tagName = "div"

  private val last = Property("")

  override def compose(): Unit =
    render(this) {
      div {
        // #keys
        on("keydown", Keys("ArrowDown", "ArrowUp").plain.prevent) { event =>   // these two, and the browser does not scroll
          last.set(event.key)
        }
        on("contextmenu", EventRule.prevent) { event =>                        // a menu of one's own in place of the browser's
          last.set(s"at ${event.x}, ${event.y}")
        }
        // #keys
        text(last) {}
      }
    }
