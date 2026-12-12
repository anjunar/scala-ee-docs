package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{ListProperty, MapProperty, Property, ReadOnlyProperty}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.statement.{dynamic, foreach, foreachIndexed, when, whenElse}
// #imports

// #when
final class WhenDemo extends ElementComponent:
  val tagName = "div"

  private val signedIn = Property(false)
  private val details  = Property(false)

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button(signedIn.map(if _ then "Sign out" else "Sign in")) { onClick(_ => signedIn.modify(!_)) }
        button("Details") { onClick(_ => details.modify(!_)) }
      }
      whenElse(signedIn) {
        paragraph { text("Welcome back.") {} }
      } {
        paragraph { text("Please sign in.") {} }
      }
      when(details) {
        paragraph { classes = "demo-result"; text("Built when it is shown, gone when it is not.") {} }
      }
    }
// #when

// #list
final class ListDemo extends ElementComponent:
  val tagName = "div"

  private val names = ListProperty("Ada", "Grace", "Barbara")
  private val more  = Iterator.from(1).map(n => s"Guest $n")

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button("Add") { onClick(_ => names.add(more.next())) }
        button("First to the end") { onClick(_ => if names.size > 1 then names.move(0, names.size - 1)) }
        button("Sort") { onClick(_ => names.sortInPlace()) }
      }
      ul {
        foreachIndexed(names) { (name, index) =>
          li {
            val likes = Property(0)                   // a row's own state moves with the row
            text(index.map(i => s"${i + 1}. $name ")) {}
            button(likes.map(n => s"♥ $n")) { onClick(_ => likes.modify(_ + 1)) }
            button("Remove") { onClick(_ => names.remove(name)) }
          }
        }
      }
    }
// #list

// #keyed
final case class Server(host: String, load: Int)

final class KeyedDemo extends ElementComponent:
  val tagName = "div"

  // A list that is replaced as a whole, as an answer of a server is.
  private val servers = Property(Seq(Server("berlin", 12), Server("paris", 40), Server("rome", 73)))

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button("Measure again") {
          onClick(_ => servers.modify(_.map(measured).sortBy(_.load)))
        }
      }
      ul {
        foreach(servers, key = (s: Server) => s.host) { server => // a row per host
          li { text(server.map(s => s"${s.host}: ${s.load} %")) {} }
        }
      }
    }
  /** Stands for an answer of the servers. */
  private def measured(server: Server): Server = server.copy(load = (server.load * 7 + 13) % 100)
// #keyed

// #map
final class VotesDemo extends ElementComponent:
  val tagName = "div"

  private val votes = MapProperty[String, Int]()

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        Seq("Scala", "Java", "Kotlin").foreach { language =>
          button(language) { onClick(_ => votes.put(language, votes.get(language).getOrElse(0) + 1)) }
        }
      }
      ul {
        foreach(votes) { (language, count) =>         // a row per key; its value is a holder
          li { text(count.map(n => s"$language: $n")) {} }
        }
      }
    }
// #map

// #dynamic
final class DynamicDemo extends ElementComponent:
  val tagName = "div"

  private enum Step:
    case Address, Payment, Done

  private val step = Property(Step.Address)

  override def compose(): Unit =
    render(this) {
      dynamic(step) {                                    // built again for a new value
        case Step.Address => stage("Where does it go?", "To the payment", Step.Payment)
        case Step.Payment => stage("How is it paid?", "Order", Step.Done)
        case Step.Done    => stage("Thank you.", "Once more", Step.Address)
      }
    }

  private def stage(question: String, action: String, next: Step)(using AbstractComponent): Unit =
    paragraph { text(question) {} }
    button(action) { onClick(_ => step.set(next)) }
// #dynamic
