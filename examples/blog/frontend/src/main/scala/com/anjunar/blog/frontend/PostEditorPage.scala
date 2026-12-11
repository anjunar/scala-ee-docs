package com.anjunar.blog.frontend

import com.anjunar.blog.model.{Account, AuthorSummary, BlogPost, ContentFormat}
import com.anjunar.scalaee.orm.Ref
import com.anjunar.scalaee.property.{Property, Subscription, computed}
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.forms.ComboBox
import com.anjunar.scalaee.ui.forms.ComboBox.comboBox
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.forms.ServerViolation
import com.anjunar.scalaee.ui.forms.TextAreaInput.textAreaInput
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Image
import com.anjunar.scalaee.ui.html.Label.label
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.i18n.{I18nRuntime, i18n}
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.statement.when
import ember.editor.control.Editor.*
import ember.editor.control.MediaUploadStatus
import ember.editor.control.plugins.*
import java.util.UUID
import org.scalajs.dom
import scala.concurrent.ExecutionContext

/** Writing a post: its texts, its cover, its author and tags. The form's model is the post itself, as the server's
  * resource reads and writes it.
  */
final class PostEditorPage(initial: BlogPost, api: BlogApi, initialCatalog: Option[CatalogData] = None)(using
    ExecutionContext
) extends ElementComponent {
  import SaveNotice.*

  val tagName = "section"
  private val wasNew         = initial.version.get < 0
  private val actions        = new PostEditorActions(initial, api)
  private val post           = actions.post
  private val embeddedUpload = Property(MediaUploadStatus())
  private val sourceMode     = Property(false)
  private val catalog        = initialCatalog.map(new CatalogState(_, api))
  private val upload         = new MediaUploadActions(post, api)

  actions.onSaved(saved => upload.saved(saved.cover))

  private def fieldErrors(name: String) =
    actions.violations.map(_.filter(_.path == Seq(name)).map(_.message).mkString(", "))

  /** An author the post names by its summary only, where the loaded page does not contain them. */
  private def authorStub(summary: AuthorSummary): Account = {
    val account = new Account
    account.id.set(UUID.fromString(summary.id))
    account.displayName.set(summary.displayName)
    account
  }

  override def compose(): Unit = {
    import com.anjunar.scalaee.ui.html.AttributeDsl.{setAttribute as attr}
    own(Subscription.onClose { actions.dispose() })
    own(Subscription.onClose { upload.dispose() })
    catalog.foreach(value => own(Subscription.onClose { value.dispose() }))
    LanguageNavigation.protect(actions.busy, actions.dirty, embeddedUpload, upload.busy) {
      actions.busy.get || embeddedUpload.get.pending > 0 || upload.busy.get || actions.dirty.get
    }(using this)
    render(this) {
      classes = "post-editor"
      paragraph { classes = "eyebrow"; text(i18n"Editorial") {} }
      heading(1) {
        text(post.version.map(value => if (value < 0) i18n"New post" else i18n"Edit post")) {}
      }
      paragraph { text(i18n"Save your text here. Publication is managed from the preview.") {} }
      form(post) { mountedForm ?=>
        classes = "post-form"
        attr("novalidate", "")
        // #server-violations
        mountedForm.own(actions.violations.observe(values => mountedForm.setServerViolations(values)))
        // #server-violations
        // #submit
        on("submit") { event =>
          event.preventDefault()
          if (!actions.busy.get && !actions.blocked.get && !upload.busy.get && embeddedUpload.get.pending == 0) {
            mountedForm.clearErrors()
            actions.generalError.set("")
            if (mountedForm.validateBindings().nonEmpty) actions.notice.set(BindingFailed)
            else if (!mountedForm.validate()) actions.notice.set(Invalid)
            else if (post.coverImage.get.id.nonEmpty && post.coverAlt.get.forall(_.isBlank)) {
              mountedForm.setServerViolations(Seq(ServerViolation.of(
                I18nRuntime.require.resolveNow(i18n"Describe the cover image."),
                "coverAlt"
              )))
              actions.notice.set(Invalid)
            } else actions.save(() => {
              if (wasNew && !actions.dirty.get) Router.replace(s"/editorial/posts/${post.id.get}/edit")
            })
          }
        }
        // #submit
        // #title-field
        div {
          classes = "post-field"
          label { attr("for", "post-title"); text(i18n"Title") {} }
          val control = input(_.title) { fieldInput ?=>
            id = "post-title"
            attr("aria-describedby", "post-title-errors")
            fieldInput.own(fieldInput.invalid.observe(value => attr("aria-invalid", value.toString)))
          }
          paragraph {
            id = "post-title-errors"; classes = "field-error";
            text(control.messages.map(_.mkString(", "))) {}
          }
        }
        // #title-field
        div {
          classes = "post-field"
          label { attr("for", "post-slug"); text(i18n"Slug") {} }
          val control = input(_.slug) { fieldInput ?=>
            id = "post-slug"
            spellCheck = false
            attr("aria-describedby", "post-slug-help post-slug-errors")
            fieldInput.own(fieldInput.invalid.observe(value => attr("aria-invalid", value.toString)))
          }
          paragraph {
            id = "post-slug-help"; classes = "field-help";
            text(i18n"Use lowercase words separated by hyphens. Changing this changes the public URL.") {}
          }
          paragraph {
            id = "post-slug-errors"; classes = "field-error";
            text(control.messages.map(_.mkString(", "))) {}
          }
        }
        div {
          classes = "post-field"
          label { attr("for", "post-summary"); text(i18n"Summary (optional)") {} }
          val control = textAreaInput(_.summary) { fieldInput ?=>
            id = "post-summary"
            attr("rows", "3")
            attr("aria-describedby", "post-summary-help post-summary-errors")
            fieldInput.own(fieldInput.invalid.observe(value => attr("aria-invalid", value.toString)))
          }
          paragraph {
            id = "post-summary-help"; classes = "field-help";
            text(i18n"Up to 300 characters. Leave it empty to clear the summary.") {}
          }
          paragraph {
            id = "post-summary-errors"; classes = "field-error";
            text(control.messages.map(_.mkString(", "))) {}
          }
        }
        div {
          classes = "post-field"
          when(post.contentFormat.map(_ != ContentFormat.MARKDOWN)) {
            label { attr("for", "post-content"); text(i18n"Content") {} }
            val control = textAreaInput(_.content) { fieldInput ?=>
              id = "post-content"
              classes = "post-content-input"
              attr("rows", "12")
              attr("aria-describedby", "post-content-help post-content-errors")
              fieldInput.own(fieldInput.invalid.observe(value => attr("aria-invalid", value.toString)))
            }
            paragraph {
              id = "post-content-help"; classes = "field-help";
              text(
                i18n"This post uses plain text. Enable the editor to add formatting; existing punctuation stays literal."
              ) {}
            }
            button(i18n"Enable rich text") {
              buttonType("button")
              disabled = actions.busy
              onClick { _ =>
                post.content.set(PostMarkdown.fromPlainText(post.content.get))
                post.contentFormat.set(ContentFormat.MARKDOWN)
              }
            }
            paragraph {
              id = "post-content-errors"; classes = "field-error";
              text(control.messages.map(_.mkString(", "))) {}
            }
          }
          when(post.contentFormat.map(_ == ContentFormat.MARKDOWN)) {
            paragraph { id = "post-content-label"; text(i18n"Content") {} }
            button(sourceMode.map(source => if (source) i18n"Visual editor" else i18n"Edit Markdown")) {
              buttonType("button")
              disabled = embeddedUpload.map(_.pending > 0)
              onClick(_ => sourceMode.set(!sourceMode.get))
            }
            // #editor
            val control = editor("content") { document ?=>
              ariaLabelledBy = "post-content-label"
              attr("aria-describedby", "post-content-help post-content-errors")
              showModeActions = false
              markdownMode = sourceMode
              mediaUrlPolicy = PostMarkdown.mediaPolicy
              mediaUploader = PostMarkdown.uploader(api)
              onMediaStatus = status => embeddedUpload.set(status)
              basePlugin()
              headingPlugin()
              listPlugin()
              linkPlugin()
              imagePlugin()
              codePlugin()
              document.own(document.invalid.observe(value => attr("aria-invalid", value.toString)))
            }
            // #editor
            paragraph {
              id = "post-content-help"; classes = "field-help";
              text(
                i18n"Formatting is saved as Markdown. Upload JPEG or PNG images and add alternative text before saving."
              ) {}
            }
            paragraph {
              id = "post-content-errors"; classes = "field-error";
              text(control.messages.map(_.mkString(", "))) {}
            }
          }
        }
        div {
          classes = "post-field post-cover-field"
          label { attr("for", "post-cover-file"); text(i18n"Cover image") {} }
          child(new ImageFileInput(computed { upload.busy() || actions.blocked() }, upload.upload)) {}
          paragraph {
            id = "post-cover-help"; classes = "field-help";
            text(
              i18n"JPEG or PNG, up to 5 MiB and 12 megapixels. Upload first, then save the post to keep this image."
            ) {}
          }
          when(upload.busy) { paragraph { role = "status"; text(i18n"Uploading image…") {} } }
          when(upload.error.map(_.nonEmpty)) {
            paragraph {
              role = "alert"
              text(upload.error.map(status =>
                status match {
                  case Some(413)             => i18n"The image is too large. Choose a smaller file."
                  case Some(415)             => i18n"Choose a JPEG or PNG image."
                  case Some(400)             => i18n"The image could not be decoded. Check its format and dimensions."
                  case Some(401) | Some(403) => i18n"Sign in with permission to upload images."
                  case Some(429)             => i18n"The server is processing other images. Try again shortly."
                  case _                     => i18n"The upload could not be confirmed. Your post has not changed."
                }
              )) {}
            }
          }
          when(upload.preview.map(_.nonEmpty)) {
            Image.image {
              classes = "cover-preview"
              Image.src = upload.preview.map(_.map(_.source).getOrElse(""))
              Image.alt = post.coverAlt.map(_.getOrElse(""))
            }
          }
          when(computed { upload.preview().nonEmpty || upload.busy() }) {
            button(i18n"Remove cover image") { buttonType("button"); onClick(_ => upload.clear()) }
          }
          paragraph {
            id = "post-cover-errors"; classes = "field-error"
            text(fieldErrors("coverImage")) {}
          }
          label { attr("for", "post-cover-alt"); text(i18n"Image description") {} }
          val description = input(_.coverAlt) { fieldInput ?=>
            id = "post-cover-alt"
            attr("aria-describedby", "post-cover-alt-help post-cover-alt-errors")
            fieldInput.own(fieldInput.invalid.observe(value => attr("aria-invalid", value.toString)))
          }
          paragraph {
            id = "post-cover-alt-help"; classes = "field-help";
            text(i18n"Describe what the image adds to the post. Required when an image is selected.") {}
          }
          paragraph {
            id = "post-cover-alt-errors"; classes = "field-error";
            text(description.messages.map(_.mkString(", "))) {}
          }
        }
        catalog.foreach { options =>
          div {
            classes = "post-field"
            label { id = "post-author-label"; text(i18n"Author") {} }
            comboBox[Account]("author-choices", standalone = true) { choice ?=>
              id = "post-author"
              ariaLabelledBy = "post-author-label"
              attr("aria-describedby", "post-author-help post-author-errors")
              ComboBox.converter = (account: Account) =>
                account.displayName.get.filter(_.nonEmpty)
                  .getOrElse(I18nRuntime.require.resolveNow(i18n"Unnamed author"))
              ComboBox.identityBy = (account: Account) => account.id.get
              choice.placeholder(I18nRuntime.require(using choice).resolveNow(i18n"Choose an author"))
              var syncing = false
              def show(): Unit = {
                val authorId = post.author.get.id
                val loaded   = options.authors.snapshot
                val missing  = post.writer.filter(w => authorId.exists(_.toString == w.id) && !loaded.exists(_.id.get.toString == w.id))
                val items    = loaded ++ missing.map(authorStub)
                syncing = true
                try {
                  ComboBox.items[Account].setAll(items)
                  // The selection, not the value: the box sets its value from the selection once it is composed.
                  ComboBox.selection[Account].setAll(items.find(account => authorId.contains(account.id.get)).toSeq)
                } finally syncing = false
              }
              choice.own(options.authors.onChange(_ => show()))
              choice.own(post.author.onChange((_, next) =>
                if (!syncing && Option(choice.value.get).map(_.id.get) != next.id) show()
              ))
              choice.own(choice.value.onChange((_, account) =>
                if (!syncing) post.author.set(Option(account).fold(Ref.empty[Account])(Ref.of))
              ))
              show()
            }
            paragraph {
              id = "post-author-help"; classes = "field-help";
              text(i18n"Only the public name appears with the post.") {}
            }
            paragraph {
              id = "post-author-errors"; classes = "field-error";
              text(fieldErrors("author")) {}
            }
            button(i18n"Clear author") { buttonType("button"); onClick(_ => post.author.set(Ref.empty)) }
            when(options.nextAuthors.map(_.nonEmpty)) {
              button(i18n"Load more authors") {
                buttonType("button"); disabled = options.busy; onClick(_ => options.moreAuthors())
              }
            }
          }
          div {
            classes = "post-field"
            label { id = "post-tags-label"; text(i18n"Tags") {} }
            child(new TagSelection(computed { options.tags().snapshot }, post.tags, post.tagSummaries)) {}
            paragraph {
              id = "post-tags-help"; classes = "field-help";
              text(i18n"Choose up to 20 shared tags. Removing a selection keeps the tag available to other posts.") {}
            }
            paragraph {
              id = "post-tags-errors"; classes = "field-error";
              text(fieldErrors("tags")) {}
            }
            button(i18n"Clear tags") { buttonType("button"); onClick(_ => post.tags.clear()) }
            when(options.nextTags.map(_.nonEmpty)) {
              button(i18n"Load more tags") {
                buttonType("button"); disabled = options.busy; onClick(_ => options.moreTags())
              }
            }
          }
          when(options.failed) {
            paragraph { role = "alert"; text(i18n"More choices could not be loaded. Try the load button again.") {} }
          }
        }
        when(actions.notice.map(_.isError)) {
          div {
            role = "alert"
            classes = "form-error"
            paragraph {
              text(actions.notice.map(value =>
                value match {
                  case Invalid  => i18n"Review the fields and save again."
                  case Conflict =>
                    i18n"This post changed elsewhere. Your edits are still here. Copy what you need before discarding and reloading."
                  case SignedOut => i18n"Your session ended. Your edits are still here. Sign in again before reloading."
                  case Forbidden => i18n"You can no longer save this post. Your edits are still here."
                  case BindingFailed => i18n"The form could not bind its fields. Saving is unavailable."
                  case _ => i18n"The save could not be confirmed. Check the editorial list before trying again."
                }
              )) {}
            }
            when(actions.generalError.map(_.nonEmpty)) { paragraph { text(actions.generalError) {} } }
          }
        }
        div {
          classes = "editorial-controls"
          button(i18n"Save post") {
            buttonType("submit")
            disabled = computed {
              actions.busy() || actions.blocked() || upload.busy() || embeddedUpload().pending > 0
            }
          }
          when(actions.busy) { paragraph { role = "status"; text(i18n"Saving… You can keep writing.") {} } }
          when(actions.notice.map(value => value == Saved || value == NewerEdits)) {
            paragraph {
              role = "status"
              text(actions.notice.map(value =>
                if (value == Saved) i18n"Saved." else i18n"Saved. Your newer edits still need saving."
              )) {}
            }
          }
        }
      }
      div {
        classes = "editorial-controls"
        when(post.version.map(_ >= 0)) {
          routerLink(s"/editorial/posts/${post.id.get}") { text(i18n"Open preview") {} }
          when(actions.blocked) {
            button(i18n"Discard my edits and reload") {
              buttonType("button")
              onClick { _ =>
                if (Rendering.isBrowser(using this))
                  dom.window.location.assign(Router.requireCurrent.hrefFor(s"/editorial/posts/${post.id.get}/edit"))
              }
            }
          }
        }
        routerLink("/editorial") { text(i18n"Back to editorial") {} }
        routerLink("/account") { text(i18n"Your account") {} }
      }
    }
  }
}
