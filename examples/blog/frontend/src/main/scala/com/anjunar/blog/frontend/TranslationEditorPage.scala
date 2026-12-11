package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogPost, BlogPostStatus, BlogPostTranslation}
import com.anjunar.scalaee.property.computed
import org.scalajs.dom
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.statement.when
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Label.label
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.property.Property
import ember.editor.control.Editor.*
import ember.editor.control.MediaUploadStatus
import ember.editor.control.plugins.*
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.forms.TextAreaInput.textAreaInput
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

import scala.concurrent.ExecutionContext
import scala.scalajs.js
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.property.Subscription

final class TranslationEditorPage(
  post: BlogPost,
  initial: BlogPostTranslation,
  api: BlogApi
)(using ExecutionContext) extends ElementComponent {
  val tagName = "section"
  private val actions = new TranslationActions(post, initial, api)
  private val translation = actions.translation
  private val sourceMode = Property(false)
  private val upload = Property(MediaUploadStatus())

  override def compose(): Unit = {
    import com.anjunar.scalaee.ui.html.AttributeDsl.{setAttribute as attr}
    own(Subscription.onClose { actions.dispose() })
    LanguageNavigation.protect(actions.busy, actions.dirty, upload) {
      actions.dirty.get || actions.busy.get || upload.get.pending > 0
    }(using this)
    render(this) {
      classes = "translation-editor post-editor"
      heading(1) { text(i18n"German translation") {} }
      paragraph {
        text(i18n"The English source stays unchanged. Save a draft, then publish the translation separately.") {}
      }
      if (post.status.get != BlogPostStatus.PUBLISHED) {
        paragraph { text(i18n"The post itself is a draft. Neither language is public yet.") {} }
      }
      paragraph {
        role = "status"
        text(translation.published.map(value => if (value) i18n"Published" else i18n"Draft")) {}
      }
      div {
        classes = "translation-columns"
        div {
          classes = "translation-source"
          heading(2) { text(i18n"English source") {} }
          div {
            lang = "en"
            heading(3) { text(post.title) {} }
            paragraph { text(post.summary.map(_.getOrElse(""))) {} }
            child(new PostContent(post)) {}
          }
        }
        form(translation) { mountedForm ?=>
          classes = "post-form"
          attr("novalidate", "")
          mountedForm.own(actions.violations.observe(values => mountedForm.setServerViolations(values)))
          on("submit") { event =>
            event.preventDefault()
            if (!actions.busy.get && !actions.blocked.get && upload.get.pending == 0) {
              mountedForm.clearErrors()
              actions.generalError.set("")
              if (mountedForm.validateBindings().nonEmpty) actions.notice.set(SaveNotice.BindingFailed)
              else if (!mountedForm.validate()) actions.notice.set(SaveNotice.Invalid)
              else actions.save()
            }
          }
          div {
            classes = "post-field"
            label { attr("for", "translation-title"); text(i18n"Title") {} }
            val control = input(_.title) { fieldInput ?=>
              attr("aria-invalid", fieldInput.invalid.map(_.toString))
              id = "translation-title"
              lang = translation.locale.get
              attr("aria-describedby", "translation-title-errors")
            }
            paragraph {
              id = "translation-title-errors"; classes = "field-error";
              text(control.messages.map(_.mkString(", "))) {}
            }
          }
          div {
            classes = "post-field"
            label { attr("for", "translation-summary"); text(i18n"Summary (optional)") {} }
            val control = textAreaInput(_.summary) { fieldInput ?=>
              attr("aria-invalid", fieldInput.invalid.map(_.toString))
              id = "translation-summary"
              lang = translation.locale.get
              attr("rows", "3")
              attr("aria-describedby", "translation-summary-errors")
            }
            paragraph {
              id = "translation-summary-errors"; classes = "field-error";
              text(control.messages.map(_.mkString(", "))) {}
            }
          }
          div {
            classes = "post-field"
            paragraph { id = "translation-content-label"; text(i18n"Content") {} }
            button(sourceMode.map(value => if (value) i18n"Visual editor" else i18n"Edit Markdown")) {
              buttonType("button")
              disabled = upload.map(_.pending > 0)
              onClick(_ => sourceMode.set(!sourceMode.get))
            }
            val control = editor("content") { fieldInput ?=>
              attr("aria-invalid", fieldInput.invalid.map(_.toString))
              ariaLabelledBy = "translation-content-label"
              lang = translation.locale.get
              attr("aria-describedby", "translation-content-errors")
              showModeActions = false
              markdownMode = sourceMode
              mediaUrlPolicy = PostMarkdown.mediaPolicy
              mediaUploader = PostMarkdown.uploader(api)
              onMediaStatus = status => upload.set(status)
              basePlugin()
              headingPlugin()
              listPlugin()
              linkPlugin()
              imagePlugin()
              codePlugin()
            }
            paragraph {
              id = "translation-content-errors"; classes = "field-error";
              text(control.messages.map(_.mkString(", "))) {}
            }
          }
          div {
            classes = "editorial-controls"
            button(i18n"Save translation") {
              buttonType("submit")
              disabled = computed { actions.busy() || actions.blocked() || upload().pending > 0 }
            }
            when(actions.links.map(_.exists(_.rel == "publish"))) {
              button(i18n"Publish translation") {
                buttonType("button")
                disabled = computed { actions.busy() || actions.dirty() || actions.blocked() || upload().pending > 0 }
                onClick(_ => actions.run("publish"))
              }
            }
            when(actions.links.map(_.exists(_.rel == "retract"))) {
              button(i18n"Retract translation") {
                buttonType("button")
                disabled = computed { actions.busy() || actions.dirty() || actions.blocked() || upload().pending > 0 }
                onClick(_ => actions.run("retract"))
              }
            }
          }
          when(actions.busy) { paragraph { role = "status"; text(i18n"Saving…") {} } }
          when(actions.notice.map(_ != SaveNotice.Idle)) {
            paragraph {
              role = "status"
              text(actions.notice.map(value =>
                value match {
                  case SaveNotice.Saved                              => i18n"Translation saved."
                  case SaveNotice.NewerEdits                         => i18n"Saved. Your newer edits still need saving."
                  case SaveNotice.Invalid | SaveNotice.BindingFailed => i18n"Check the highlighted fields."
                  case SaveNotice.Conflict  => i18n"The translation changed. Reload before saving again."
                  case SaveNotice.SignedOut => i18n"Your session ended. Sign in again."
                  case SaveNotice.Forbidden => i18n"This action is no longer allowed. Reload to check your access."
                  case _                    => i18n"The action could not be confirmed. Reload to check the post."
                }
              )) {}
            }
          }
          when(actions.generalError.map(_.nonEmpty)) {
            paragraph { role = "alert"; text(actions.generalError) {} }
          }
          when(actions.blocked) {
            button(i18n"Discard my edits and reload") {
              buttonType("button")
              onClick { _ =>
                if (Rendering.isBrowser(using this)) dom.window.location.assign(
                  Router.requireCurrent.hrefFor(s"/editorial/posts/${post.id.get}/translations/de")
                )
              }
            }
          }
          when(computed { !actions.dirty() && !actions.busy() }) {
            routerLink(s"/editorial/posts/${post.id.get}") { text(i18n"Back to post") {} }
          }
        }
      }
    }
  }
}
