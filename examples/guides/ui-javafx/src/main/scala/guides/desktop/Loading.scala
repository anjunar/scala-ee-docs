package guides.desktop

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.component.AbstractCustomComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.javafx.control.button.Button.button
import com.anjunar.scalaee.ui.javafx.control.text.Label.label
import com.anjunar.scalaee.ui.javafx.dsl.EventDsl.onAction
import com.anjunar.scalaee.ui.javafx.layout.VBox.vbox

import java.nio.file.{Files, Path}
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success}

// #loading
final class LineCount(file: Path) extends AbstractCustomComponent:

  private val status = Property("Not counted yet.")

  override def compose(): Unit =
    render(this) {
      vbox {
        button("Count the lines") { onAction(_ => count()) }
        label(status) {}
      }
    }

  private def count(): Unit =
    status.set("Counting …")
    Future(Files.lines(file).count())(using ExecutionContext.global)  // not on the FX thread
      .onComplete {                                                   // back on it
        case Success(lines) => status.set(s"$lines lines")
        case Failure(error) => status.set(error.getMessage)
      }(using environment.executionContext)
// #loading
