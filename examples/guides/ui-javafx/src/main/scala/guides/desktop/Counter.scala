package guides.desktop

// #counter-imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.component.AbstractCustomComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.javafx.component.FxRuntime
import com.anjunar.scalaee.ui.javafx.control.button.Button.button
import com.anjunar.scalaee.ui.javafx.control.text.Label.label
import com.anjunar.scalaee.ui.javafx.dsl.EventDsl.onAction
import com.anjunar.scalaee.ui.javafx.dsl.LayoutDsl.spacing
import com.anjunar.scalaee.ui.javafx.layout.VBox.vbox
// #counter-imports

// #counter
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
// #counter
