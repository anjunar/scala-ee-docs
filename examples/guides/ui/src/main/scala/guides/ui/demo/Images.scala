package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.setAttribute
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.FigCaption.figcaption
import com.anjunar.scalaee.ui.html.Figure.figure
import com.anjunar.scalaee.ui.html.Image.*
import com.anjunar.scalaee.ui.html.TextComponent.text
// #imports

// #image
final class ImageDemo extends ElementComponent:
  val tagName = "div"

  private val shown = Property(ImageDemo.pictures.head)

  override def compose(): Unit =
    render(this) {
      figure {
        image {
          src = shown.map(_.address)                   // a new picture without a new element
          alt = shown.map(_.description)
          intrinsicWidth = 320              // reserves the place before the picture is there
          intrinsicHeight = 180
        }
        figcaption { text(shown.map(_.description)) {} }
      }
      div {
        classes = "demo-actions"
        ImageDemo.pictures.foreach { picture =>
          button(picture.description) { onClick(_ => shown.set(picture)) }
        }
      }
    }
// #image

object ImageDemo:
  final case class Picture(description: String, address: String)

  private def drawing(sky: String, hills: String): String =
    val svg = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 320 180'>" +
      s"<rect width='320' height='180' fill='$sky'/><circle cx='250' cy='52' r='24' fill='#ffe9a8'/>" +
      s"<path d='M0 130 Q70 70 150 120 T320 100 V180 H0Z' fill='$hills'/></svg>"
    "data:image/svg+xml," + svg.replace("#", "%23").replace("<", "%3C").replace(">", "%3E").replace(" ", "%20")

  val pictures: Seq[Picture] = Seq(
    Picture("Hills by day", drawing("#8ec5ee", "#4d8a57")),
    Picture("Hills at dusk", drawing("#57508f", "#2f3b57"))
  )

// #responsive
/** A picture in three widths: the browser takes the one that fits the place. */
final class Teaser(name: String, description: String) extends ElementComponent:
  val tagName = "figure"

  override def compose(): Unit =
    render(this) {
      image {
        src = s"/media/$name-800.webp"
        srcset = Seq(400, 800, 1600).map(w => s"/media/$name-$w.webp ${w}w").mkString(", ")
        setAttribute("sizes", "(max-width: 700px) 100vw, 50vw")
        alt = description
        loading = "lazy"                                 // loaded when the reader comes near
        decoding = "async"
        intrinsicWidth = 800
        intrinsicHeight = 450
      }
    }
// #responsive
