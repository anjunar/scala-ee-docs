# Combo box

A combo box lets the visitor choose from objects. The value is the object itself and not a text that stands for it, and the
rows look the way you draw them.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Choices.scala#imports
import com.anjunar.scalaee.property.{Property, ReadOnlyProperty, computed}
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.ComboBox.*
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.InputContainer.inputContainer
import com.anjunar.scalaee.ui.forms.Placeholder.{placeholder, placeholder_=}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
```

</details>

For a handful of fixed texts, the browser's own [`selectInput`](forms.md#the-controls) is the better choice. It is native on
a phone, and a screen reader knows it.

The examples choose among these:

```scala src=guides/ui/src/main/scala/guides/ui/demo/Choices.scala#members
final case class Member(id: Int, name: String, role: String)

object Member:
  val all: Vector[Member] = Vector(
    Member(1, "Ada Lovelace", "Analysis"),
    Member(2, "Grace Hopper", "Compilers"),
    Member(3, "Barbara Liskov", "Types"),
    Member(4, "Frances Allen", "Optimisation"),
    Member(5, "Radia Perlman", "Networks")
  )
```

## In a form

[▶ Live example](https://docs.anjunar.com/en/guides/ui/combo-box#in-a-form "component: ui/owner")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Choices.scala#bound
@reflect final class Project:
  val owner = Property(Option.empty[Member])               // a project may have no owner yet

final class OwnerDemo extends ElementComponent:
  val tagName = "div"

  private val project = Project()

  override def compose(): Unit =
    render(this) {
      form(project) {
        classes = "demo-form"
        inputContainer("Owner") {
          comboBox[Member]("owner") {
            items = Member.all
            converter = _.name                     // the text of the closed box and of a row
            identityBy = _.id                        // what makes two values the same choice
          }
        }
      }
      div {
        classes = "demo-actions"
        button("Nobody") { onClick(_ => project.owner.set(None)) }
        button("Grace") { onClick(_ => project.owner.set(Member.all.lift(1))) }
      }
      paragraph {
        classes = "demo-result"
        text(project.owner.map(_.fold("no owner")(m => s"${m.name}, ${m.role}"))) {}
      }
    }
```

The box is a [control](forms.md) like the others: it binds to a member, has messages, and can be read only with
`editable = false`. `comboBox(_.owner)` names a member that holds the type itself. A member of `Option` is bound by name, with
the type of the rows, as here.

`identityBy` matters as soon as the rows come from a server. The model holds one `Member(2, …)` and the list that was just
loaded holds another; the box treats them as one, because they have the same id. Without it, two values are the same when they
are equal. When the list is replaced, the box takes over the new object.

## Rows and the closed box

[▶ Live example](https://docs.anjunar.com/en/guides/ui/combo-box#rows-and-the-closed-box "component: ui/rendered-choice")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Choices.scala#rendered
final class RenderedDemo extends ElementComponent:
  val tagName = "div"

  private val status = Property("Nobody chosen.")

  override def compose(): Unit =
    render(this) {
      // without a form: it keeps its own value
      comboBox[Member]("reviewer", standalone = true) { box ?=>
        placeholder = "Choose a reviewer"
        items = Member.all
        identityBy = _.id
        rowHeight = 56                                     // every row has this height
        dropdownHeight = 220
        itemRenderer { (member, chosen) =>                 // a row: `chosen` is a holder
          div {
            classes = "demo-member"
            classIf("is-chosen", chosen)
            span { classes = "demo-member__name"; text(member.name) {} }
            span { classes = "demo-member__role"; text(member.role) {} }
          }
        }
        valueRenderer(member => text(s"${member.name} (${member.role})") {})
        footerRenderer {                               // below the rows, and always in sight
          button("Invite somebody") {
            onClick { _ =>
              box.openProperty.set(false)                  // a click in the footer leaves it open
              status.set("An invitation.")
            }
          }
        }
        own(computed(selection().snapshot).onChange { (_, chosen) =>
          status.set(chosen.headOption.fold("Nobody chosen.")(m => s"${m.name} reviews."))
        })
      }
      paragraph { classes = "demo-result"; text(status) {} }
    }
```

* `itemRenderer` draws a row. It gets the item, and a holder that says whether the item is chosen. The supplied styles do not
  mark chosen rows, so draw the mark here, or style `.ui-combo-box__item.is-selected`.
* `valueRenderer` draws the closed box. Without it, the text of `converter` stands there.
* `footerRenderer` draws what stays below the rows, such as a way to add what is missing. A click there leaves the list open.
* The list is a [table](table.md) underneath. Only the rows in sight exist, so ten thousand items are no more work than ten.
  In return, every row has the height `rowHeight`.

## Several at once

[▶ Live example](https://docs.anjunar.com/en/guides/ui/combo-box#several-at-once "component: ui/team")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Choices.scala#multiple
final class TeamDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      val team = comboBox[Member]("team", standalone = true) {
        placeholder = "Choose the team"
        items = Member.all
        converter = _.name
        identityBy = _.id
        multiSelect = true                            // the list stays open, and rows toggle
        selectionText = all => s"${all.size} chosen: ${all.map(_.name).mkString(", ")}"
      }
      paragraph {
        classes = "demo-result"
        text(computed(team.selectionProperty().snapshot.map(_.role).mkString(", "))) {}
      }
    }
```

`selection` is a `ListProperty` with everything chosen, in the order of choosing. The value, which a form would bind, is the
first of them. For a member that is a list, let the two follow each other: write `selection` into the model when it changes.

## Settings

| Setting | Meaning |
|---|---|
| `items` | the rows: any collection. Read it as a `ListProperty` to add and remove |
| `converter` | the text of an item |
| `identityBy` | what makes two items the same |
| `placeholder` | the text of an empty box |
| `multiSelect`, `selectionText` | several choices, and the text that sums them up |
| `rowHeight`, `dropdownHeight`, `dropdownWidth` | in pixels: 36, 240, and the width of the box |
| `itemRenderer`, `valueRenderer`, `footerRenderer` | drawing |

`openProperty` says whether the list is open, and opens and closes it. The list is an [overlay](windows.md), so the box needs
a `viewport` around it. If there is no room below, it opens above.

Enter and Space open and close the list, the arrow keys open it, and Escape closes it.

The box loads nothing by itself. For a search on the server, put an [input](forms.md) beside it or into the footer, and set
the items to the answer.

<!-- pages: written by docsSync -->

---

[← Forms](forms.md) · [Contents](../../SUMMARY.md) · [Image cropper →](image-cropper.md)
