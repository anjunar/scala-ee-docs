# Links

A link is a node around its text, and its address has passed a policy. No other address can get into a document.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/ember/links "component: ember/links")

Select a few words, press the link button and enter an address. Then try `javascript:alert(1)`: the form shows what the policy
says, and the document does not change.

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

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#links
val bench = Workbench("Read the manual first.\n")
bench.select("the manual")
// checked and normalised
val address = bench.links.parse(" HTTPS://example.com/Manual ").toOption.get
bench.session.dispatch(LinkCommands.SetLink, LinkTarget(address, Some("All of it")))
val linked = "[the manual](https://example.com/Manual \"All of it\")"
assertEquals(bench.markdown, s"Read $linked first.\n")

bench.caretAfter("the man")  // anywhere in the link
bench.session.dispatch(LinkCommands.RemoveLink)
assertEquals(bench.markdown, "Read the manual first.\n")
```

| Situation | `SetLink` |
|---|---|
| words are selected | the words become a link; bold parts stay bold |
| the caret stands in a link | its address changes |
| the caret stands elsewhere | nothing, the command answers `Pass` |
| the selection covers several paragraphs | a link in each |

`RemoveLink` takes the link away and leaves its words. Two neighbouring links with the same target become one, a link in a link
loses the inner one, and a link without content disappears.

## The policy

A `LinkUrl` cannot be built by hand. It comes from `LinkUrlPolicy.parse`, and so do the addresses in a Markdown text, in stored
JSON and in pasted HTML. There is one door, so there is none to forget.

```scala src=guides/ember/src/test/scala/guides/ember/FeatureSuite.scala#link-policy
val tricks = Vector(
  "javascript:alert(1)", "java\tscript:alert(1)",
  "JaVaScRiPt:alert(1)", "&#106;avascript:alert(1)"
)
tricks.foreach(trick => assert(LinkUrlPolicy.default.parse(trick).isLeft, trick))

val intranet = LinkUrlPolicy(schemes = Set("https"), allowRelative = false)
assert(intranet.parse("/pages/1").isLeft)
assert(LinkUrlPolicy.internalOnly.parse("/pages/1").isRight)
```

| Policy | What it allows |
|---|---|
| `LinkUrlPolicy.default` | `http`, `https`, `mailto`, `tel`, and relative addresses |
| `LinkUrlPolicy.internalOnly` | relative addresses only |
| `LinkUrlPolicy(schemes = Set("https"), allowRelative = false)` | exactly what it says |

Browsers forgive a lot in an address: they skip spaces, line breaks in the middle of `java script:` and character references
like `&#106;`. The policy therefore first writes the address as a browser would read it and looks at the scheme afterwards. The
path keeps its upper and lower case.

## Asking for the address

The button above opens a small form below the toolbar. While the focus is there, somebody may still type in the document, so the
form remembers the place and not the text:

```scala src=guides/ember/src/main/scala/guides/ember/demo/AskForm.scala#ask
/** What a toolbar button asks for, in two fields below the toolbar. `capture` remembers the place,
  * so the words stay chosen while the focus is here, whatever else changes the text meanwhile.
  */
final class AskForm(service: EditorDialogService, backToText: () => Unit)
    extends ElementComponent:
  val tagName = "div"

  private final case class Question(
      first: String,
      second: String,
      place: DialogTarget,
      answer: (DialogTarget, String, String) => Either[EditorError, Unit]
  )

  private val question = Property(Option.empty[Question])
  private val one      = Property("")
  private val other    = Property("")
  private val problem  = Property("")

  def ask(first: (String, String), second: (String, String))(
      answer: (DialogTarget, String, String) => Either[EditorError, Unit]
  ): Either[EditorError, Unit] =
    service.capture().map { place =>
      one.set(first._2)
      other.set(second._2)
      problem.set("")
      question.set(Some(Question(first._1, second._1, place, answer)))
    }

  override def compose(): Unit =
    render(this) {
      dynamic(question)(_.foreach { asked =>  // built anew for every question
        form { (_: Form[Any]) ?=>
          classes = "demo-form"
          inputContainer(asked.first) {
            input("first") { own(stringValueProperty.bindBidirectional(one)) }
          }
          inputContainer(asked.second) {
            input("second") { own(stringValueProperty.bindBidirectional(other)) }
          }
          paragraph { classes = "demo-error"; text(problem) {} }
          button("Apply") { buttonType("submit") }
          button("Cancel") { onClick(_ => close(asked)) }
          on("submit") { _ =>
            asked.answer(asked.place, one.get, other.get) match
              case Right(_) =>
                question.set(None)            // the place is used up
                backToText()
              // the fields stay as they are
              case Left(error) => problem.set(error.message)
          }
        }
      })
    }

  private def close(asked: Question): Unit =
    service.cancel(asked.place)
    question.set(None)
    backToText()
```

`EditorDialogService.capture()` returns a `DialogTarget`, which can be used once. If the words it belongs to were deleted in the
meantime, `run` answers with an error instead of linking something else.

```scala src=guides/ember/src/main/scala/guides/ember/demo/Tools.scala#links
def links: ToolbarGroup = ToolbarGroup("Link", Vector(
  ToolbarAction("link", "Link …", () => ready, () => askLink(), icon = Some("link")),
  command("unlink", "Remove the link", "link_off", LinkCommands.RemoveLink, ()) {
    CommandState(ready.enabled && linkAtCaret.isDefined)
  }
))

private def linkAtCaret = session.selection
  .collect { case range: RangeSelection => range.focus }
  .flatMap(Links.linkAt(session.document, _))

private def askLink(): Either[EditorError, Unit] =
  val target = linkAtCaret.map(_.target)
  asking.ask(
    "Address" -> target.fold("https://")(_.url.value),
    "Title"   -> target.flatMap(_.title).getOrElse("")
  // the policy's answer is the error
  ) { (place, address, title) => service.setLink(place, address, title) }
```

`scala-ee-ui-ember-toolbar` also has a finished `LinkDialog`, a modal window that uses the same service.

## In the HTML

A link is written as it is, with its address and its title. To open other sites in a new tab is a decision of the page:
`LinkSupport.openingExternally` in place of the usual description adds `target="_blank"` and `rel="noopener noreferrer"` to
addresses outside.

<!-- pages: written by docsSync -->

---

[← Lists](lists.md) · [Contents](../../../SUMMARY.md) · [Code →](code.md)
