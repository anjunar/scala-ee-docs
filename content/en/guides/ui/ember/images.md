# Images and uploads

An image is a node with an address and a text for those who do not see it. The file itself is never in the document.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/images "component: ember/images")

The example starts with a drawing of this site. The button asks for another address and takes what the policy allows.

<details><summary>Imports</summary>

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#imports
import ember.editor.clipboard.{ClipboardData, ClipboardService}
import ember.editor.code.{CodeCommands, CodeInfo}
import ember.editor.core.*
import ember.editor.image.*
import ember.editor.link.{LinkCommands, LinkTarget, LinkUrlPolicy}
import ember.editor.list.{ListCommands, ListKind}
import ember.editor.richtext.*
import ember.editor.table.*
import guides.ember.demo.Workbench
```

</details>

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#images
val bench   = Workbench("Before after\n")
val address = bench.media.parse("/media/harbour.webp").toOption.get
bench.caretAfter("Before ")
bench.session.dispatch(
  ImageCommands.InsertImage,
  ImageNode(NodeId("boats"), MediaReference(address, Some(MediaId("17"))), alt = "Boats")
)
assertEquals(bench.markdown, "Before ![Boats](/media/harbour.webp)after\n")

bench.session.update(_.select(NodeSelection(Set(NodeId("boats")))))
bench.session.dispatch(ImageCommands.UpdateImage, image =>
  image.copy(width = PositivePixels.parse(320), alt = "Two boats")
)
assert(bench.json.contains(""""width": 320""") && bench.json.contains(""""mediaId": "17""""))
```

| Field of `ImageNode` | |
|---|---|
| `source` | a `MediaReference`: the address, and an id of the application if it has one |
| `alt` | the text in place of the image; an empty one says that the image is decoration, and is written as `alt=""` |
| `title` | what a browser shows when the mouse rests on it |
| `width`, `height` | `PositivePixels`, so that the page keeps the place free before the image is there |

`InsertImage` puts it where the caret stands, in the middle of a text too. `UpdateImage` takes a function from the selected image
to the new one. The node keeps its id, so whatever remembers the image still finds it.

Markdown has no form for a size or an id. The export [reports them as lost](markdown.md#what-markdown-cannot-say); JSON keeps both.

## Which addresses are allowed

A link is followed by someone who wants to. An image is fetched by the page itself, from a host the author has named, and the
reader's address goes along. So images have a policy of their own, and it is stricter.

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#media-policy
val default = MediaUrlPolicy.default
assert(default.parse("https://example.com/a.png").isRight)
val refused = Vector("http://example.com/a.png", "data:image/png;base64,AAAA", "//example.com/a.png")
refused.foreach(address => assert(default.parse(address).isLeft, address))

val ours = MediaUrlPolicy(hosts = Some(Set("cdn.example.com")))
// loads from evil.example
assert(ours.parse("https://cdn.example.com@evil.example/a.png").isLeft)
```

| Policy | What it allows |
|---|---|
| `MediaUrlPolicy.default` | `https`, and relative addresses |
| `MediaUrlPolicy.allowingHttp` | `http` as well |
| `MediaUrlPolicy.internalOnly` | relative addresses only |
| `MediaUrlPolicy(hosts = Some(Set("cdn.example.com")))` | `https` from these hosts |

`data:` and `blob:` are never allowed. A document with files in it would be megabytes long, and a `blob:` address means nothing on
the next page.

The [control](control.md) takes a `mediaUrlPolicy` of its own type, for addresses of the site itself.

## Uploading

Where the files go is the application's business. It gives the control a `MediaUploader`, and the control does the rest: the
button, pasting, dropping, the place in the text, and the state.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/images#uploading "component: ember/upload")

```scala src=guides/ember/src/main/scala/guides/ember/demo/Controls.scala#upload
/** In place of a server: a second later the file has an address. */
final class StandInUploader(address: String) extends MediaUploader:
  def upload(file: dom.File, signal: dom.AbortSignal): Future[UploadedMediaReference] =
    val answer = Promise[UploadedMediaReference]()
    js.timers.setTimeout(1000.0) {
      // the editor was closed
      if signal.aborted then answer.failure(js.JavaScriptException("cancelled"))
      else if file.size > 2_000_000 then
        answer.failure(RuntimeException(s"${file.name} is larger than 2 MB"))
      else answer.success(UploadedMediaReference(src = address, mediaId = file.name))
    }
    answer.future

final class UploadExample(address: String) extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      editor("upload", standalone = true) {
        value = "Choose an image with the toolbar, or paste one.\n"
        showModeActions = false
        mediaUploader = StandInUploader(address)
        basePlugin()
        imagePlugin()
      }
    }
```

Press the button, or paste an image from the clipboard. "Uploading" appears, and a second later the image. You can go on writing
meanwhile; the place moves with the text. If it is deleted, the image is not inserted.

| | |
|---|---|
| `upload(file, signal)` | answers with `UploadedMediaReference(src, mediaId)` once the file is stored |
| `signal` | is aborted when the editor is closed: give it to `fetch` |
| a failed `Future` | its message is shown to the user, and `mediaStatusProperty` has it as `error` |
| what may be chosen | PNG, JPEG, WebP and GIF; SVG is not accepted, because it can contain scripts |

The address that comes back goes through `mediaUrlPolicy` like any other. Check the file on the server again: its type, its size
and who sends it. What the browser says about them is only what the browser says.

Undo takes the image out of the text. It does not delete the file, and neither does removing the image. Which files are still used
is a question for the server when it stores the text.

<!-- pages: written by docsSync -->

---

[← Code](code.md) · [Contents](../../../SUMMARY.md) · [Tables →](tables.md)
