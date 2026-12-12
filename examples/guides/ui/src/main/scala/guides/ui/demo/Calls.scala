package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.rs.client.Cancellation
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Input.{input, stringValueProperty}
import com.anjunar.scalaee.ui.forms.InputContainer.inputContainer
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.rest.Latest
import com.anjunar.scalaee.ui.statement.foreach

import scala.concurrent.{Future, Promise}
import scala.scalajs.js.timers.{clearTimeout, setTimeout}
import scala.util.{Failure, Success}
// #imports

// #search-server
/** Stands for the server: an answer takes most of a second, and a call can be cancelled. */
object Library:
  def find(word: String, cancellation: Cancellation): Future[Vector[String]] =
    val answer = Promise[Vector[String]]()
    val timer  = setTimeout(700) {
      val titles = Book.shelf(8).map(_.title)
      answer.trySuccess(titles.filter(_.toLowerCase.contains(word.toLowerCase)))
    }
    cancellation.onCancel { () =>
      clearTimeout(timer)
      answer.tryFailure(RuntimeException("cancelled"))
    }
    answer.future
// #search-server

// #latest
final class SearchDemo extends ElementComponent:
  val tagName = "div"

  private val word  = Property("")
  private val found = Property(Vector.empty[String])
  private val note  = Property("Type quickly: only the last call is answered.")
  private var sent  = 0

  override def compose(): Unit =
    render(this) {
      val latest = Latest()                               // belongs to this component

      inputContainer("Title") {
        input("word", standalone = true) { own(word.bindBidirectional(stringValueProperty)) }
      }
      own(word.onChange { (_, sought) =>
        sent += 1
        val number = sent
        note.set(s"Call $number is on its way.")
        latest.callTry(Library.find(sought, _)) {
          case Success(titles) => found.set(titles); note.set(s"Call $number was answered.")
          case Failure(error)  => note.set(s"No answer: ${error.getMessage}")
        }
      })
      ul { foreach(found, identity)(title => li { text(title) {} }) }
      paragraph { classes = "demo-result"; text(note) {} }
    }
// #latest
