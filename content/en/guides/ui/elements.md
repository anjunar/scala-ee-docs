# Elements

Every HTML element is a function that opens a block. Inside the block stand its attributes, classes and styles, its
text and its children.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Elements.scala#imports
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
```

</details>

## The factories

Each factory lives in an object of the same name in `com.anjunar.scalaee.ui.html`, so `div` is
`com.anjunar.scalaee.ui.html.Div.div`.

| Group | Factories |
|---|---|
| Page | `html`, `head`, `body`, `header`, `main`, `footer`, `nav`, `aside`, `section`, `new Article` |
| Text | `text(value)`, `heading(level)`, `paragraph`, `span`, `anchor`, `label` |
| Lists | `ul`, `ol`, `li`, `dl`, `dt`, `dd` |
| Boxes | `div`, `vbox`, `hbox`, `drawer`, see [Layout](layout.md) |
| Media | `image`, `figure`, `figcaption`, `iframe`, see [Images](images.md) |
| Actions and fields | `button`, see [Events and buttons](events.md); `textArea`, `option`, `fieldset`, `legend`; inputs are in [Forms](forms.md) |

## Text

`text(value) {}` adds a text node. The value is a string, a holder of a string, a [message](i18n.md), or a holder of
messages; a holder's text changes in place. Text is never markup: `text("<b>") {}` shows the four characters, so a
user's input cannot become HTML.

## Attributes

[▶ Live example](https://docs.anjunar.com/en/guides/ui/elements#attributes "component: ui/attributes")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Elements.scala#attributes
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
```

Attributes every element may have are in `AttributeDsl`: `id`, `role`, `lang`, `title`, `placeholder`, `inputMode`,
`autoComplete`, `spellCheck`, `tabIndex`, `dateTime`, and `ariaLabel`, `ariaLabelledBy`, `ariaControls`, `ariaHidden`,
`ariaExpanded`, `ariaPressed`. Anything else is `setAttribute("name", value)`, whose value may be a holder as well, and
`removeAttribute`. A property of the DOM node, such as `scrollTop`, is set with `PropertyDsl.setProperty`.

Scala writes `title = "…"` as a call of `title_=`, and that needs the getter too. Import both names, as the list above
does: `import AttributeDsl.{title, title_=}`, or `import AttributeDsl.*`.

## Classes and styles

The look belongs in a stylesheet, and the component says which classes it has. Inline styles are for values known only at
run time:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/elements#classes-and-styles "component: ui/styles")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Elements.scala#styles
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
```

| Expression | Does |
|---|---|
| `classes = "a b"`, `classes = Seq("a", "b")` | sets the element's classes |
| `addClass("a")` | adds one that a later `classes = …` keeps: for a component's own classes |
| `classIf("a", holder)` | adds and removes a class with a `Boolean` holder |
| `style { width = "240px" }` | sets a property that has a name in `StyleDsl`, about forty of them |
| `style { css("aspect-ratio", "1 / 1") }` | sets any property by its CSS name |

Both take holders. Inside a class that extends `ElementComponent`, `addClass` is that component's own method, wherever the
call stands; for the element of a nested block use `classes` or `classIf`. The components of Scala EE UI carry `ui-…`
classes of their own; [Styles](styling.md) describes the stylesheet that goes with them.

## An element without a factory

`details`, `summary`, `table`, `video`: an element the DSL has no name for is a component of two lines:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/elements#an-element-without-a-factory "component: ui/tag")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Elements.scala#tag
/** An element the DSL has no factory for. */
final class Tag(val tagName: String) extends ElementComponent

object Tag:
  def tag(name: String)(init: Tag ?=> Unit)(using AbstractComponent): Tag = child(new Tag(name))(init)
```

```scala src=guides/ui/src/main/scala/guides/ui/demo/Elements.scala#tag-use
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
```

## The node itself

A library that wants a DOM node gets it from `afterCompose()`: `DomNodes.option(host)` answers the node in a browser and
`None` during a server render. Ask `Rendering.isBrowser` before touching `window` or `document`, and undo what the
library did with `own(Subscription.onClose { … })`. [Rendering on the server](rendering.md) explains why, and what must
wait for the hydration.

<!-- pages: written by docsSync -->

---

[← Components](components.md) · [Contents](../../SUMMARY.md) · [Events and buttons →](events.md)
