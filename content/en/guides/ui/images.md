# Images

`image` is the `img` element with its attributes as setters, so that a picture does not move the page while it loads and
is not loaded before someone can see it.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Images.scala#imports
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
```

</details>

## A picture that can change

[▶ Live example](https://docs.anjunar.com/en/guides/ui/images#a-picture-that-can-change "component: ui/image")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Images.scala#image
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
```

The picture here is a drawing in a `data:` address; `src` is usually a path or an address of your server. Where `src` is a
holder, a new value loads into the same element.

| Setter | Attribute | Meaning |
|---|---|---|
| `src` | `src` | the address; an empty one removes the attribute instead of loading the page itself |
| `alt` | `alt` | what the picture shows, as a text or a [message](i18n.md); `alt = ""` for a decoration |
| `intrinsicWidth`, `intrinsicHeight` | `width`, `height` | the picture's own size: the browser reserves its place and its ratio |
| `loading` | `loading` | `lazy` loads it when it comes near the visible part |
| `decoding` | `decoding` | `async` lets the page continue while the picture is decoded |
| `fetchPriority` | `fetchpriority` | `high` for the one large picture at the top of a page |
| `srcset` | `srcset` | the same picture in several sizes |

`width` and `height` as styles are something else: the size the picture is shown in. Set the intrinsic size always, and the
shown size in the stylesheet, for instance `max-width: 100%; height: auto`.

## Several sizes

```scala src=guides/ui/src/main/scala/guides/ui/demo/Images.scala#responsive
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
```

The browser chooses from `srcset` by the width in `sizes` and by the screen's density. Keep `src` for the one that reads
neither.

## Pictures from your users

[ImageCropper](image-cropper.md) is the form control that takes a picture from a file, lets the user cut it, and gives it to
the model with a thumbnail. A picture from the server that needs the user's session loads like any other; the browser sends
the cookies of the same origin.

<!-- pages: written by docsSync -->

---

[← Layout](layout.md) · [Contents](../../SUMMARY.md) · [Statements →](statements.md)
