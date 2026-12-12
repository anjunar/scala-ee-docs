# Statements

Control flow in a page is made of components too. A statement follows a holder, mounts a block when it is needed, and
disposes it, with everything it owns, when it is not.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Statements.scala#imports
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
```

</details>

An ordinary `if` or `foreach` of Scala inside a block runs once, when the component is composed. That is right for what
never changes while the component lives. For what does, use a statement:

| Statement | Shows |
|---|---|
| `when(active) { … }` | its block while `active` is `true` |
| `whenElse(active) { … } { … }` | the first block or the second |
| `foreach(list) { element => … }` | a block per element of a `ListProperty` |
| `foreachIndexed(list) { (element, index) => … }` | the same, with the element's position as a holder |
| `foreach(holder, key) { element => … }` | a block per key of a `Seq` in a property; `element` is a holder |
| `foreach(set) { … }`, `foreach(map) { (key, value) => … }` | a block per element or entry; `value` is a holder |
| `dynamic(holder) { value => … }` | a block for the current value, built again for a new one |

## when and whenElse

[▶ Live example](https://docs.anjunar.com/en/guides/ui/statements#when-and-whenelse "component: ui/when")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Statements.scala#when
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
```

The block is built each time it is shown, and its state starts anew. To keep the state of something hidden, keep it
mounted and toggle a class, or hold the state outside.

## foreach over a list

A `ListProperty` reports what changed: inserted, removed, replaced, moved, sorted. `foreach` does the same to its rows, so a
row that only moves keeps its elements, its focus and its state:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/statements#foreach-over-a-list "component: ui/list")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Statements.scala#list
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
```

Like a few names, then sort: the hearts stay with their names.

## foreach by key

Data from a server usually arrives as a whole new list. Keep it in a `Property[Seq[A]]` and say what identifies an element.
A key that stays keeps its row, and the row's holder gets the new value:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/statements#foreach-by-key "component: ui/keyed")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Statements.scala#keyed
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
```

Two elements with the same key are refused with an `IllegalArgumentException`, because one of them would be lost.

## foreach over a map

[▶ Live example](https://docs.anjunar.com/en/guides/ui/statements#foreach-over-a-map "component: ui/votes")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Statements.scala#map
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
```

## dynamic

`dynamic` builds its block for the value there is, and builds it again when the value changes. It fits steps, kinds and
pages, where the new content has little in common with the old:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/statements#dynamic "component: ui/dynamic")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Statements.scala#dynamic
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
```

Where only a text or an attribute depends on the value, give the holder to the setter instead; that changes one node and
keeps the rest. `dynamic(holder)` without a block takes a holder of components and shows the one it holds.

## Long lists

`foreach` mounts a row for every element. From some hundred rows on, use a [table](table.md), a
[grid](data-grid.md) or a [list](virtual-list.md), which mount only the rows in sight.

<!-- pages: written by docsSync -->

---

[← Images](images.md) · [Contents](../../SUMMARY.md) · [Router →](router.md)
