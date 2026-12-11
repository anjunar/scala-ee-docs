package com.anjunar.blog.frontend

import org.scalajs.dom
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.statement.when
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.Label.label
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.browser.DomNodes
import com.anjunar.scalaee.ui.component.HostNode
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.{input, inputType, inputType_=}
import com.anjunar.scalaee.ui.forms.SelectInput.selectInput
import com.anjunar.scalaee.ui.forms.SelectOption
import com.anjunar.scalaee.validation.constraints.Size
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

import scala.annotation.meta.field
import scala.scalajs.js
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.html.ElementComponent
final class PostSearchForm(search: PostSearch) extends ElementComponent {
  val tagName = "div"
  private val fields = new PostSearchFields(search)
  private val invalid = Property(false)

  override def beforeHostBinding(node: HostNode): Unit =
    if (Rendering.isHydrating(using this)) {
      // Native controls can be edited while the browser bundle is still loading.
      // Capture before bindings write defaults; restore through the model after claims finish.
      val element = DomNodes.raw(node).asInstanceOf[dom.Element]
      val pending = Seq(
        "query" -> fields.query,
        "status" -> fields.status,
        "sort" -> fields.sort,
        "limit" -> fields.limit
      ).flatMap { (name, property) =>
        Option(element.querySelector(s"[name='$name']")).collect {
          case input: dom.HTMLInputElement   => property -> input.value
          case select: dom.HTMLSelectElement => property -> select.value
        }
      }
      Rendering.afterHydration(pending.foreach((property, value) => property.set(value)))(using this)
    }

  override def compose(): Unit = {
    import com.anjunar.scalaee.ui.html.AttributeDsl.{setAttribute as attr}
    LanguageNavigation.protect(fields.query, fields.status, fields.sort, fields.limit) {
      fields.changed
    }(using this)
    render(this) {
      classes = "post-search"
      form(fields) { mountedForm ?=>
        classes = "search-form"
        role = "search"
        attr("novalidate", "")
        on("submit") { event =>
          event.preventDefault()
          invalid.set(false)
          val bindings = mountedForm.validateBindings()
          val valid = mountedForm.validate()
          if (bindings.nonEmpty || !valid) invalid.set(true)
          else {
            try Router.navigate(fields.submitted(search.editorial).url)
            catch { case _: HttpFailure => invalid.set(true) }
          }
        }
        div {
          classes = "search-query"
          label {
            attr("for", "post-query")
            text(i18n"Search posts") {}
          }
          val control = input(_.query) { fieldInput ?=>
            id = "post-query"
            inputType = "search"
            attr("maxlength", "100")
            attr("aria-describedby", "search-help search-errors")
            fieldInput.own(fieldInput.invalid.observe(value => attr("aria-invalid", value.toString)))
          }
          paragraph {
            id = "search-help"
            classes = "field-help"
            text(i18n"Search title, slug or summary.") {}
          }
          paragraph {
            id = "search-errors"
            classes = "field-error"
            text(control.messages.map(_.mkString(", "))) {}
          }
        }
        if (search.editorial) {
          div {
            label {
              attr("for", "post-status")
              text(i18n"Publication status") {}
            }
            selectInput(
              _.status,
              Seq(
                SelectOption("", i18n"All statuses"),
                SelectOption("DRAFT", i18n"Draft"),
                SelectOption("PUBLISHED", i18n"Published")
              )
            ) { id = "post-status" }
          }
        }
        div {
          label {
            attr("for", "post-sort")
            text(i18n"Sort by") {}
          }
          selectInput(
            _.sort,
            Seq(
              SelectOption("newest", i18n"Newest first"),
              SelectOption("oldest", i18n"Oldest first"),
              SelectOption("title", i18n"Title A–Z"),
              SelectOption("title-desc", i18n"Title Z–A")
            )
          ) { id = "post-sort" }
        }
        div {
          label {
            attr("for", "post-limit")
            text(i18n"Posts per page") {}
          }
          selectInput(
            _.limit,
            (Seq(10, 20, 50, 100) :+ search.limit).distinct.sorted.map(value =>
              SelectOption(value.toString, Property(value.toString))
            )
          ) { id = "post-limit" }
        }
        div {
          classes = "search-buttons"
          button(i18n"Search") { buttonType("submit") }
          routerLink(search.path) { text(i18n"Reset search") {} }
        }
        when(invalid) {
          paragraph { role = "alert"; text(i18n"Check the search fields and try again.") {} }
        }
      }
    }
  }
}
