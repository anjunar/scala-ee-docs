package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{Property, computed}
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.ImageCropper.*
import com.anjunar.scalaee.ui.forms.{Media, Thumbnail}
import com.anjunar.scalaee.ui.forms.Placeholder.{placeholder, placeholder_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Image.{alt, alt_=, image, src, src_=}
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.statement.when
// #imports

// #cropper
@reflect final class Portrait:
  val picture = Property[Media](null)                      // null until a picture is chosen

final class CropperDemo extends ElementComponent:
  val tagName = "div"

  private val portrait = Portrait()

  override def compose(): Unit =
    render(this) {
      form(portrait) {
        imageCropper(_.picture) {
          placeholder = "Choose a portrait"
          windowTitle = "Crop the portrait"
          aspectRatio = 1.0                       // a square; without it the visitor decides
          outputMaxWidth = 800                   // the picture is made smaller, never larger
          outputMaxHeight = 800
          thumbnailMaxWidth = 320
          thumbnailMaxHeight = 320
        }
      }
      when(portrait.picture.map(_ != null)) {
        image {
          src = portrait.picture.map { media =>
            if media == null then "" else dataUrl(media.thumbnail.get)
          }
          alt = "The thumbnail"
        }
      }
      paragraph {
        classes = "demo-result"
        text(portrait.picture.map {
          case null  => "no picture"
          case media =>
            import media.*
            s"${name.get}, ${contentType.get}, ${data.get.length} characters"
        }) {}
      }
    }

  private def dataUrl(picture: Thumbnail): String =
    s"data:${picture.contentType.get};base64,${picture.data.get}"
// #cropper
