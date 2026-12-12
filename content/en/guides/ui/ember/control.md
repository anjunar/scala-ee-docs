# The editor control

`editor` is an element like any other, and its value is Markdown. On the server it is a text area, or the finished HTML if
nobody may write; in the browser both become the editor.

<details><summary>Imports</summary>

```scala src=guides/ember/src/main/scala/guides/ember/demo/Controls.scala#imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Editable.{editable, editable_=}
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.forms.InputContainer.inputContainer
import com.anjunar.scalaee.ui.forms.Placeholder.{placeholder, placeholder_=}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaPressed, ariaPressed_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.validation.constraints.{NotBlank, Size}
import ember.editor.control.{MediaUploader, UploadedMediaReference}
import ember.editor.control.Editor.*
import ember.editor.control.plugins.*
import org.scalajs.dom

import scala.concurrent.{Future, Promise}
import scala.scalajs.js
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/control "component: ember/control")

```scala src=guides/ember/src/main/scala/guides/ember/demo/Controls.scala#control
final class ControlExample extends ElementComponent:
  val tagName = "div"

  private val writable = Property(true)
  private val source   = Property(false)
  private val words    = Property(
    "## A control\n\nIts value is **Markdown**.\n\n- in a form\n- or alone\n"
  )

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        button("Writable") {
          ariaPressed = writable
          onClick(_ => writable.set(!writable.get))
        }
        button("Markdown source") {
          ariaPressed = source
          onClick(_ => source.set(!source.get))
        }
      }
      editor("control", standalone = true) {
        placeholder = "Write something …"
        value = words.get
        editable = writable      // the same property: a switch outside, or the editor's own
        markdownMode = source
        showModeActions = false  // the buttons above do it here
        ribbonToolbar()          // or menuToolbar(), floatingToolbar()

        basePlugin()             // paragraphs, marks, undo
        headingPlugin()
        listPlugin()
        linkPlugin()
        imagePlugin()
        tablePlugin()
        codePlugin()
        horizontalRulePlugin()

        own(valueProperty.observe(words.set))
      }
      div { classes = "demo-result"; text(words) {} }
    }
```

The result below the editor is its value, after every change. Switch to the Markdown source, change a word there, and switch
back: both views edit the same value.

## The value

`value = …` sets the Markdown, `valueProperty` is the property behind it, to observe or to bind. An editor with
`standalone = true` is a control of its own. Without it the editor stands in a form and belongs to the model's property of
its name; that is [the next page](form-field.md).

The value is CommonMark with tables, and one addition: an image may carry its width, `![Boats](/media/17){width=320}`.
Three things an editor cannot show are raw HTML, `~~strike~~` and `==mark==`. A text with one of them opens as source, with
a line that says so. Nothing is thrown away.

## What the toolbar offers

A plug-in adds a group of buttons.

| Plug-in | Its buttons |
|---|---|
| `basePlugin` | bold, italic, inline code |
| `headingPlugin` | paragraph, three headings, quote |
| `listPlugin` | bulleted and numbered list, indent, outdent |
| `linkPlugin` | a link, with its dialog |
| `imagePlugin` | an image from an address or a file |
| `tablePlugin` | a table, its rows and columns |
| `codePlugin` | a code block |
| `horizontalRulePlugin` | a horizontal rule |

An editor without any plug-in offers all of them but the tables. The plug-ins are about buttons, not about the text: a document
that comes with a table shows it and keeps it, whether `tablePlugin` is there or not. Undo and redo are always offered.

`ribbonToolbar()` is the default. `menuToolbar()` puts the same buttons into menus, and `floatingToolbar()` shows them only
above a selection.

## Who may write

| Setting | Effect |
|---|---|
| `editable = false` | the text to read, without a toolbar |
| `editable = property` | the same property for both sides: a switch outside, or the editor's own |
| `showModeActions = false` | no switch in the editor between editing, reading and the source |
| `markdownMode = true` | starts with the source; a property works here too |
| `placeholder = "…"` | shown while there is no text |

The switch between writing and reading is a link, so it works without JavaScript. The address it leads to carries
`?control.editor=editable` or `readonly`, with the editor's name in front, and the server renders the page accordingly.
`editUrl` and `readonlyUrl` replace the addresses, `editLabel` and `readonlyLabel` the words.

> A page that only shows an article needs no editor for it. `MarkdownCodec` and `DocumentView.renderToHtml` turn the text into
> HTML on the server, and the browser loads nothing ([Server and browser](rendering.md)).

## Images

`imagePlugin` asks for an address, and `mediaUrlPolicy` decides which one is accepted. The default, `MediaUrlPolicy.internal`,
takes paths of the same site only: one slash at the beginning, and no way up or out. With a `mediaUploader` the button offers
a file as well, and so do pasting and dropping one ([Images and uploads](images.md)).

## Words in the interface

The control speaks English and uses the [language of the application](../i18n.md) where its catalogue has the words. The
messages are in `EditorMessages`; a catalogue translates them like its own.

## Colours for code

Code blocks are coloured by the browser over the text, without elements of their own. The page decides how:

```css
::highlight(ember-tok-keyword) { color: #a0461d; }
::highlight(ember-tok-string)  { color: #4a7524; }
::highlight(ember-tok-comment) { color: #858b82; }
```

Without the rules code is plain. [Code](code.md#colours) has the other names.

## When the control is not enough

The control is made of the engine the other pages of this section are about: a [document](document.md), a
[session](session.md), [extensions](extensions.md), a view and a toolbar. An application that wants a node of its own, another
toolbar or another format puts these parts together itself. It is about two hundred lines, and the live examples here are all
built that way.

<!-- pages: written by docsSync -->

---

[← Rich text with scalajs-ember 2.0](../ember.md) · [Contents](../../../SUMMARY.md) · [The editor in a form →](form-field.md)
