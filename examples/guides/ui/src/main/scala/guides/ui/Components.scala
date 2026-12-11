package guides.ui


// #imports
import com.anjunar.scalaee.property.{ListProperty, Property, computed}
import com.anjunar.scalaee.ui.context.Context
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.html.VBox.vbox
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.statement.{foreach, when}
// #imports

// #counter
final class Counter extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      val count = Property(0)
      vbox {
        text(count.map(n => s"Count: $n")) {}       // follows the property while the component lives
        button(i18n"Increment") { onClick(_ => count.set(count.get + 1)) }
      }
    }
// #counter

// #statements
final class Shopping(items: ListProperty[String]) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      heading(2) { text(i18n"Shopping list") {} }
      when(computed(items().isEmpty)) {                  // shown while the list is empty
        paragraph { text(i18n"Nothing to buy.") {} }
      }
      ul {
        foreach(items) { item => li { text(item) {} } } // one item per element, moved and removed with the list
      }
    }
// #statements

// #context
/** A value for a whole subtree, without passing it down. */
val CurrentUser = Context.create[String]("currentUser")

final class Shell(user: String) extends ElementComponent:
  val tagName = "main"

  override def compose(): Unit =
    render(this) {
      CurrentUser.provide(user)
      child(new Greeting) {}
    }

final class Greeting extends ElementComponent:
  val tagName = "p"

  override def compose(): Unit =
    render(this) { text(s"Hello, ${CurrentUser.require}") {} }
// #context
