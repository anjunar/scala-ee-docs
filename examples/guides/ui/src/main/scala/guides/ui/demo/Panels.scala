package guides.ui.demo

// #imports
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
// #imports

// #tabs
final class TabsDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      val unread = Property(2)
      val shown  = tabs {
        tab("Overview") {
          paragraph { text("A tab's block is composed when the tab is opened.") {} }
        }
        tab(unread.map(n => s"Messages ($n)")) {           // a title that follows a holder
          button("Read one") { onClick(_ => unread.modify(n => math.max(0, n - 1))) }
        }
        tab("Counter") { child(new CounterDemo) {} }
      }
      div {
        classes = "demo-actions"
        button("Back to the overview") { onClick(_ => shown.setSelectedIndex(0)) }
      }
      paragraph {
        classes = "demo-result"
        text(shown.selectedIndexProperty.map(index => s"tab $index is open")) {}
      }
    }
// #tabs

// #kept
final class KeptTabsDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      tabs {
        renderMode = RenderMode.KeepMountedHidden    // every tab is composed once, and stays
        tab("Left") { child(new CounterDemo) {} }
        tab("Right") { child(new CounterDemo) {} }
      }
    }
// #kept

// #carousel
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
// #carousel
