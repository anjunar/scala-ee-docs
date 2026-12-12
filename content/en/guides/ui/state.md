# State

A component's state is held in Property values. The page follows them: a text, a class, an attribute or a whole block
changes when the value behind it changes, and nothing else is touched.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/State.scala#imports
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
```

</details>

## A value and what follows from it

`Property(0)` holds a value that changes. `map` and `computed` make holders that follow others. A setter of the DSL
takes either a plain value or such a holder:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/state#a-value-and-what-follows-from-it "component: ui/counter")

```scala src=guides/ui/src/main/scala/guides/ui/demo/State.scala#counter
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
```

| Expression | What it is |
|---|---|
| `Property(initial)` | a holder you write: `set(value)`, `modify(f)`, `get` |
| `holder.map(f)` | a holder that follows one other |
| `computed { a() + b() }` | a holder that follows every holder read with `()` inside |
| `ListProperty(…)`, `SetProperty`, `MapProperty` | a collection that reports each change as steps |
| `ReadOnlyProperty[A]` | what a component offers others: they read and follow it, and cannot write it |

Inside `computed`, `count()` reads the value and notes the dependency, while `count.get` only reads it. A derived value
is computed when it is first needed and again after one of its sources has changed; where the new value equals the old
one, nothing downstream runs.

## Where state lives

State that only the page cares about, such as whether a panel is open, is a `private val` of its component. State the
application cares about belongs into a class of its own, a view model without a word about elements:

```scala src=guides/ui/src/main/scala/guides/ui/demo/State.scala#basket-model
final case class Article(name: String, cents: Int)

/** What the page knows, without a word about how it looks. */
final class Basket:
  val articles = ListProperty[Article]()

  val total: ReadOnlyProperty[Int] = computed(articles().iterator.map(_.cents).sum)
  val label: ReadOnlyProperty[String] =
    computed(s"${articles().size} articles, ${total() / 100}.${f"${total() % 100}%02d"} €")

  def add(article: Article): Unit = articles.add(article)
  def cheapestFirst(): Unit       = articles.sortInPlace()(using Ordering.by(_.cents))
```

[▶ Live example](https://docs.anjunar.com/en/guides/ui/state#where-state-lives "component: ui/basket")

```scala src=guides/ui/src/main/scala/guides/ui/demo/State.scala#basket-view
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
```

The view model is tested without a page, and it runs unchanged under [JavaFX](javafx.md):

```scala src=guides/ui/src/test/scala/guides/ui/DemoSuite.scala#model-test
test("a basket adds up"):
  val basket = new Basket
  basket.add(Article("Tea", 349))
  basket.add(Article("Apple", 45))
  assertEquals(basket.label.get, "2 articles, 3.94 €")
  basket.cheapestFirst()
  assertEquals(basket.articles.snapshot.map(_.name), Vector("Apple", "Tea"))
```

## Listening yourself

The DSL's setters register their listeners for you. Where your own code listens, it hands the subscription to the
component with `own`, which closes it when the component goes:

```scala src=guides/ui/src/main/scala/guides/ui/demo/State.scala#owned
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
```

| Method | Calls the listener |
|---|---|
| `holder.onChange((before, after) => …)` | after each change |
| `holder.observe(value => …)` | at once with the current value, then after each change |
| `list.onChange(change => …)` | with the steps of each change: inserted, removed, replaced, moved |

A listener registered without `own` keeps running after its component is gone, and keeps the component in memory. Own
every subscription, or register it through the DSL.

## Several writes, one change

An event handler runs in a batch: however many properties it writes, listeners and derived values see the end state
once. Tasks of `UiThread` and the continuations of a `Future` on `environment.executionContext` run the same way. Code
that writes several properties outside of these wraps them in `Property.batch { … }`.

## Two holders, one value

`a.bindBidirectional(b)` keeps two properties equal in both directions, which is how a form field holds a model's
property. `a.bind(source)` makes `a` follow `source`, and refuses `set` until `a.unbind()`. Both answer a
subscription for `own`.

The [Property guide](../property/index.md) describes the holders themselves: equality, transactions, collections, and
typed paths through a model.

<!-- pages: written by docsSync -->

---

[← UI](index.md) · [Contents](../../SUMMARY.md) · [Components →](components.md)
