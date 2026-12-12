package guides.ui.demo

// #imports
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
// #imports

// #members
final case class Member(id: Int, name: String, role: String)

object Member:
  val all: Vector[Member] = Vector(
    Member(1, "Ada Lovelace", "Analysis"),
    Member(2, "Grace Hopper", "Compilers"),
    Member(3, "Barbara Liskov", "Types"),
    Member(4, "Frances Allen", "Optimisation"),
    Member(5, "Radia Perlman", "Networks")
  )
// #members

// #bound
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
// #bound

// #rendered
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
// #rendered

// #multiple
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
// #multiple
