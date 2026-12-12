package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.ui.component.{AbstractComponent, AbstractCustomComponent, UiThread}
import com.anjunar.scalaee.ui.context.Context
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render, renderInto}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.{Div, ElementComponent}
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.statement.{foreach, when}
import com.anjunar.scalaee.ui.text.TextValue
// #imports

import scala.concurrent.duration.DurationInt

// #card
/** A framed box with a title, a body and a row of actions. */
final class Card extends ElementComponent:
  val tagName = "section"

  val titleProperty = Property("")
  private var body: Div    = scala.compiletime.uninitialized
  private var actions: Div = scala.compiletime.uninitialized

  override def compose(): Unit =
    render(this) {
      addClass("demo-card")
      heading(4) { text(titleProperty) {} }
      body = div {}                                        // two places the caller fills
      actions = div { classes = "demo-actions" }
    }

object Card:
  /** The factory: adds a card to the component whose block calls it; the block fills the card's body. */
  def card(init: Card ?=> AbstractComponent ?=> Unit)(using AbstractComponent): Card =
    val mounted = child(new Card) {}
    renderInto(mounted.body) { init(using mounted) }
    mounted

  /** A setter: takes a text, a message or a holder of either. */
  def cardTitle_=[T](value: T)(using card: Card, text: TextValue[T]): Unit =
    TextValue.applyTo(value)(card.titleProperty.set)(using text, card)
  def cardTitle(using card: Card): String = card.titleProperty.get

  def cardActions(init: AbstractComponent ?=> Unit)(using card: Card): Unit =
    renderInto(card.actions)(init)
// #card

// #card-use
final class CardDemo extends ElementComponent:
  val tagName = "div"

  import Card.{card, cardActions, cardTitle, cardTitle_=}

  override def compose(): Unit =
    render(this) {
      val likes = Property(0)
      card {
        cardTitle = likes.map(n => s"A card with $n likes")
        paragraph { text("The body is whatever the block builds.") {} }
        cardActions {
          button("Like") { onClick(_ => likes.modify(_ + 1)) }
        }
      }
    }
// #card-use

// #stopwatch
final class Stopwatch(log: String => Unit) extends ElementComponent:
  val tagName = "p"

  override def compose(): Unit =
    val seconds = Property(0)
    log("composed")
    // stops with this component
    UiThread.interval(1.second)(seconds.modify(_ + 1))(using this)
    render(this) {
      classes = "demo-result"
      text(seconds.map(n => s"Running for $n s")) {}
    }

  override protected def onDispose(): Unit = log("disposed")

final class LifetimeDemo extends ElementComponent:
  val tagName = "div"

  private val shown = Property(false)
  private val log   = ListProperty[String]()

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button(shown.map(if _ then "Remove the stopwatch" else "Show a stopwatch")) {
          onClick(_ => shown.modify(!_))
        }
      }
      when(shown) { child(new Stopwatch(log.add)) {} }
      ul { foreach(log)(line => li { text(line) {} }) }
    }
// #stopwatch

// #context
enum Density:
  case Comfortable, Compact

/** How tight a part of the page is: known to everything below the one that provides it. */
val CurrentDensity = Context.create[Property[Density]]("density")

/** A component without an element of its own: its children stand where it is placed. */
final class Entries(names: Seq[String]) extends AbstractCustomComponent:
  override def compose(): Unit =
    render(this) {
      val density = CurrentDensity.require
      ul {
        classIf("demo-compact", density.map(_ == Density.Compact))
        names.foreach(name => li { text(name) {} })
      }
    }

final class ContextDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      val density = Property(Density.Comfortable)
      CurrentDensity.provide(density)
      div {
        classes = "demo-actions"
        Density.values.foreach(value => button(value.toString) { onClick(_ => density.set(value)) })
      }
      child(new Entries(Seq("Reflection", "Property", "CDI"))) {}
    }
// #context

// #function
/** A part of a page can be a function; it adds to the component that calls it. */
def hint(message: String)(using AbstractComponent): Unit =
  paragraph {
    classes = "demo-result"
    text(message) {}
  }
// #function
