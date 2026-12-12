package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{ListProperty, Property, ReadOnlyProperty, computed}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Button.{button, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Ol.ol
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.statement.foreach
// #imports

// #counter
final class CounterDemo extends ElementComponent:
  val tagName = "div"

  private val count  = Property(0)                       // the state
  private val parity = count.map(n => if n % 2 == 0 then "even" else "odd")

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button("−") {
          disabled = count.map(_ == 0)                   // follows the holder
          onClick(_ => count.modify(_ - 1))
        }
        button("+") { onClick(_ => count.modify(_ + 1)) }
        button("Reset") { onClick(_ => count.set(0)) }
      }
      paragraph {
        classes = "demo-result"
        text(computed(s"${count()} is ${parity()}")) {}
      }
    }
// #counter

// #basket-model
final case class Article(name: String, cents: Int)

/** What the page knows, without a word about how it looks. */
final class Basket:
  val articles = ListProperty[Article]()

  val total: ReadOnlyProperty[Int] = computed(articles().iterator.map(_.cents).sum)
  val label: ReadOnlyProperty[String] =
    computed(s"${articles().size} articles, ${total() / 100}.${f"${total() % 100}%02d"} €")

  def add(article: Article): Unit = articles.add(article)
  def cheapestFirst(): Unit       = articles.sortInPlace()(using Ordering.by(_.cents))
// #basket-model

// #basket-view
final class BasketDemo(basket: Basket) extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        BasketDemo.offers.foreach { article =>
          button(article.name) { onClick(_ => basket.add(article)) }
        }
        button("Cheapest first") { onClick(_ => basket.cheapestFirst()) }
        button("Empty") { onClick(_ => basket.articles.clear()) }
      }
      ol {
        foreach(basket.articles) { article =>
          li { text(s"${article.name}, ${article.cents} cents") {} }
        }
      }
      paragraph { classes = "demo-result"; text(basket.label) {} }
    }
// #basket-view

object BasketDemo:
  val offers: Seq[Article] = Seq(Article("Tea", 349), Article("Bread", 420), Article("Apple", 45))

// #owned
/** Writes every change of `source` into a log, for as long as it is shown. */
final class ChangeLog(source: ReadOnlyProperty[Int]) extends ElementComponent:
  val tagName = "div"

  private val lines = ListProperty[String]()

  override def compose(): Unit =
    own(source.onChange { (before, after) =>             // closed with this component
      lines.add(s"$before → $after")
    })
    render(this) {
      ol { foreach(lines)(line => li { text(line) {} }) }
    }
// #owned
