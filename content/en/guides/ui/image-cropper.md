# Image cropper

The image cropper takes a picture from the visitor's device, lets them choose the part that counts, and gives the model a
picture of the size you asked for, together with a thumbnail. Nothing is sent: the work happens in the browser.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Pictures.scala#imports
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
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/image-cropper "component: ui/cropper")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Pictures.scala#cropper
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
```

Choose a picture. A [window](windows.md) opens, so the cropper needs a `viewport` around it. Drag the frame, or one of its
corners, and apply. "Crop" opens the window again, with the original picture.

## What the model holds

The member is a `Property[Media]`, `null` until a picture is chosen:

| Holder of `Media` | Content |
|---|---|
| `id` | a UUID |
| `name` | the file's name |
| `contentType` | such as `image/png` |
| `data` | the picture in Base64, without the `data:` in front |
| `thumbnail` | a `Thumbnail` with the same members, for lists and previews |

All of them are [holders](state.md), and the JSON mapper writes the object as it is. In Base64, a picture is a third larger
than its file. For large pictures, send the bytes in a request of their own.

A picture from the server goes the other way: set the member, and the cropper shows it. `data` may then also be an address
that starts with `http`, `data:` or `blob:`.

## Settings

| Setting | Meaning |
|---|---|
| `aspectRatio` | width divided by height; without it, the visitor is free |
| `outputMaxWidth`, `outputMaxHeight` | the largest size of the result. A smaller picture is not enlarged |
| `outputType`, `outputQuality` | the type of the result, `"image/png"` by default, and the quality of JPEG and WebP, 0.92 by default |
| `thumbnailMaxWidth`, `thumbnailMaxHeight` | the same for the thumbnail, which is also the preview on the page; 160 each |
| `previewMaxWidth`, `previewMaxHeight` | the size of the picture inside the window, 480 and 360 |
| `windowTitle`, `placeholder` | texts, or [messages](i18n.md) |
| `editable` | `false` shows the picture without the buttons |

`outputType = "image/jpeg"` makes a photograph many times smaller than PNG does. A picture with transparency needs PNG or
WebP.

`addValidator(ImageValidator("A picture is needed")(_.nonEmpty))` checks the picture's data URL. The messages stand below the
picture, as with every [control](forms.md).

What arrives at the server is data from outside. Check its type and its size there, whatever the cropper did.

<!-- pages: written by docsSync -->

---

[← Combo box](combo-box.md) · [Contents](../../SUMMARY.md) · [Calendar →](calendar.md)
