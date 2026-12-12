# Carousel

A carousel shows one item of a list, with its neighbours beside it. Buttons, dots, keys and a timer lead from slide to slide.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Panels.scala#imports
import com.anjunar.scalaee.property.{ListProperty, Property, computed}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.control.carousel.Carousel
import com.anjunar.scalaee.ui.control.carousel.Carousel.*
import com.anjunar.scalaee.ui.control.tabs.Tabs.{RenderMode, renderMode, renderMode_=, tab, tabs}
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaPressed, ariaPressed_=}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/carousel "component: ui/carousel")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Panels.scala#carousel
final case class Slide(title: String, copy: String)

final class CarouselDemo extends ElementComponent:
  val tagName = "div"

  private val slides = ListProperty(
    Slide("State", "A holder changes, and the page follows."),
    Slide("Tree", "Components own what they start."),
    Slide("Server", "The same tree, as HTML."),
    Slide("Forms", "Fields bound to a model."),
    Slide("Tables", "Ten thousand rows, thirty elements.")
  )

  override def compose(): Unit =
    render(this) {
      val show = carousel[Slide] {
        items = slides
        sidePreviewCount = 1                          // how many slides peek in on each side
        slideRenderer = (slide: Slide, index: Int) => {
          div {
            classes = "demo-slide"
            heading(4) { text(s"${index + 1}. ${slide.title}") {} }
            paragraph { text(slide.copy) {} }
          }
        }
      }
      div {
        classes = "demo-actions"
        button("Play") { onClick(_ => show.autoAdvanceMsProperty.set(1500)) }
        button("Stop") { onClick(_ => show.autoAdvanceMsProperty.set(0)) }
        Seq(1, 2, 3).foreach { count =>
          button(s"$count beside it") {
            ariaPressed = show.sidePreviewCountProperty.map(_ == count)
            onClick(_ => show.setSidePreviewCount(count))
          }
        }
      }
      paragraph {
        classes = "demo-result"
        text(computed(s"slide ${show.activeIndexProperty() + 1} of ${slides().size}")) {}
      }
    }
```

`items` takes a `ListProperty`, which the carousel follows, or any collection. `slideRenderer` draws the content of a slide; it
gets the item and its position. The frame around it, the buttons and the dots are the carousel's.

| Setting | Meaning |
|---|---|
| `activeIndex` | the slide in the middle |
| `autoAdvanceMs` | milliseconds until the next slide; 0 stands still, and is the default |
| `wrapAround` | after the last comes the first; on by default |
| `sidePreviewCount` | neighbours on each side, 1 to 3. A short list shows fewer |
| `ssrShowAllStates` | on by default: the HTML from the server holds every slide |

`next()`, `previous()` and `goTo(index)` are methods of the component. The settings are holders too, with `Property` at the end
of their names, so a button can change them, as above.

## The timer

The timer belongs to the carousel: it stops when the component is disposed, and starts anew when the interval changes. It also
moves text while somebody reads it. Give a carousel that plays by itself a button that stops it, and do not start it for
visitors who ask their system for less motion.

## On the server

With `ssrShowAllStates`, the server sends all slides. A search engine reads them, and the visitor sees the others without a
wait. For slides with large pictures, switch it off: then only the open one is rendered.

## Keys

With the focus on the carousel, the arrow keys move one slide, and Home and End go to the first and the last. A text field
inside a slide keeps its keys.

<!-- pages: written by docsSync -->

---

[← Tabs](tabs.md) · [Contents](../../SUMMARY.md) · [Data from the server →](remote-data.md)
