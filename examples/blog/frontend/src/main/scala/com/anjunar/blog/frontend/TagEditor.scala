package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogTag, Link}
import com.anjunar.scalaee.property.{Subscription, computed}
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form.{editable, editable_=, form}
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Label.label
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.statement.when
import org.scalajs.dom
import scala.concurrent.ExecutionContext

/** A tag's name and slug: a new one (the catalogue's create link) or one the server lets the editors update. */
final class TagEditor(initial: BlogTag, api: BlogApi, saved: BlogTag => Unit)(using ExecutionContext)
    extends ElementComponent {
  val tagName           = "section"
  private val tag       = initial
  private val creating  = tag.version.get < 0
  private val relation  = if (creating) "create" else "update"
  if (!creating && tag.link(relation).isEmpty) throw new HttpFailure(403)
  private val suffix    = if (creating) "new" else tag.id.get.toString
  private var baseline  = (tag.name.get, tag.slug.get)
  private def dirty     = (tag.name.get, tag.slug.get) != baseline
  private val actions   = new MetadataSave[BlogTag](
    () => {
      val body = BlogJsonClient.mapper.read[BlogTag](BlogJsonClient.mapper.write(tag))
      if (creating) api.changing(api.tags(_.create(body))) else api.changing(api.tags(_.save(body, body)))
    },
    value => {
      saved(value)
      if (creating) {
        // The form starts over for the next tag, with a new identity.
        tag.id.set(new BlogTag().id.get)
        tag.name.set("")
        tag.slug.set("")
      } else {
        tag.version.set(value.version.get)
        tag.links = value.links
      }
      baseline = (tag.name.get, tag.slug.get)
    }
  )

  override def compose(): Unit = {
    own(Subscription.onClose { actions.dispose() })
    render(this) {
      classes = "catalog-editor"
      LanguageNavigation.protect(actions.busy, tag.name, tag.slug) {
        actions.busy.get || dirty
      }(using this)
      heading(3) {
        if (creating) text(i18n"New tag") {} else text(tag.name) {}
      }
      form(tag) { mounted ?=>
        if (creating) ariaLabel = i18n"New tag" else ariaLabel = tag.name
        editable = actions.busy.map(!_)
        mounted.own(actions.fields.observe(values => mounted.setServerViolations(values)))
        on("submit") { event =>
          event.preventDefault()
          mounted.clearErrors()
          if (mounted.validateBindings().isEmpty && mounted.validate()) actions()
        }
        label {
          AttributeDsl.setAttribute("for", s"tag-name-$suffix");
          text(if (creating) i18n"New tag name" else i18n"Tag name") {}
        }
        val nameControl = input(_.name) {
          id = s"tag-name-$suffix"
          AttributeDsl.setAttribute("aria-describedby", s"tag-name-errors-$suffix")
        }
        paragraph {
          id = s"tag-name-errors-$suffix"; classes = "field-error";
          text(nameControl.messages.map(_.mkString(", "))) {}
        }
        label {
          AttributeDsl.setAttribute("for", s"tag-slug-$suffix");
          text(if (creating) i18n"New tag slug" else i18n"Tag slug") {}
        }
        val slugControl = input(_.slug) {
          id = s"tag-slug-$suffix"
          spellCheck = false
          AttributeDsl.setAttribute("aria-describedby", s"tag-slug-errors-$suffix")
        }
        paragraph {
          id = s"tag-slug-errors-$suffix"; classes = "field-error";
          text(slugControl.messages.map(_.mkString(", "))) {}
        }
        when(actions.error.map(_.nonEmpty)) {
          paragraph {
            role = "alert"
            text(actions.error.map(value =>
              value match {
                case Some(400) => i18n"Review the tag fields."
                case Some(409) => i18n"The tag conflicts with saved data. Review the fields or reload."
                case _         => i18n"The save could not be confirmed. Reload to check the tag."
              }
            )) {}
          }
        }
        button(if (creating) i18n"Create tag" else i18n"Save tag") {
          buttonType("submit")
          disabled = computed { actions.busy() || actions.blocked() }
        }
        when(actions.blocked) {
          button(i18n"Reload authors and tags") {
            buttonType("button")
            onClick(_ => if (Rendering.isBrowser(using this)) dom.window.location.reload())
          }
        }
      }
    }
  }
}
