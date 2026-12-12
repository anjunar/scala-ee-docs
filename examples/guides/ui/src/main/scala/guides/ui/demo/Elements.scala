package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{Property, ReadOnlyProperty, computed}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Anchor.{anchor, href, href_=, rel, rel_=, target, target_=}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaHidden, ariaHidden_=, dateTime, dateTime_=, id, id_=, setAttribute, title, title_=}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{addClass, classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.StyleDsl.*
import com.anjunar.scalaee.ui.html.TextComponent.text
// #imports

// #attributes
final class AttributesDemo extends ElementComponent:
  val tagName = "p"

  override def compose(): Unit =
    render(this) {
      id = "family-link"                                 // attributes of any element
      title = "Opens in a new tab"
      setAttribute("data-kind", "external")              // one the DSL has no name for
      text("The sources are on ") {}
      anchor() {                         // an element's own attributes come with its factory
        href = "https://github.com/anjunar"
        target = "_blank"
        rel = "noopener noreferrer"
        text("GitHub") {}
      }
      text(".") {}
    }
// #attributes

// #styles
final class StylesDemo extends ElementComponent:
  val tagName = "div"

  private val size    = Property(120)
  private val rounded = Property(false)

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button("Smaller") { onClick(_ => size.modify(n => math.max(60, n - 20))) }
        button("Larger") { onClick(_ => size.modify(n => math.min(260, n + 20))) }
        button("Round") { onClick(_ => rounded.modify(!_)) }
      }
      div {
        classes = "demo-box"                             // the look: rules of a stylesheet
        classIf("demo-box--round", rounded)      // a class that comes and goes with a holder
        style {                                          // values known only at run time
          width = size.map(n => s"${n}px")
          css("aspect-ratio", "1 / 1")
        }
        text(size.map(n => s"$n px")) {}
      }
    }
// #styles

// #tag
/** An element the DSL has no factory for. */
final class Tag(val tagName: String) extends ElementComponent

object Tag:
  def tag(name: String)(init: Tag ?=> Unit)(using AbstractComponent): Tag = child(new Tag(name))(init)
// #tag

// #tag-use
final class TagDemo extends ElementComponent:
  val tagName = "div"

  import Tag.tag

  override def compose(): Unit =
    render(this) {
      tag("details") {
        tag("summary") { text("What is in the box?") {} }
        tag("time") {
          dateTime = "2026-12-12"
          text("The twelfth of December") {}
        }
      }
    }
// #tag-use
