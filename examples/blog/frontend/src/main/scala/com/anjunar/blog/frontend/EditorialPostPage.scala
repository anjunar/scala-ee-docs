package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogPost, BlogPostStatus}
import com.anjunar.scalaee.property.Subscription
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Image
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.statement.{dynamic, when}
import scala.concurrent.ExecutionContext

/** A post as the editors preview it, with the actions its links offer. */
final class EditorialPostPage(initial: BlogPost, api: BlogApi, retry: () => Unit)(using ExecutionContext)
    extends ElementComponent {
  val tagName         = "section"
  private val actions = new EditorialActions(initial, api)
  private val id      = initial.id.get.toString

  override def compose(): Unit = {
    own(Subscription.onClose { actions.dispose() })
    LanguageNavigation.protect(actions.busy)(actions.busy.get)(using this)
    render(this) {
      classes = "editorial-detail"
      paragraph { classes = "eyebrow"; text(i18n"Editorial preview") {} }
      heading(1) { text(actions.current.map(_.title.get)) {} }
      paragraph {
        classes = "publication-status"
        role = "status"
        ariaLabel = i18n"Publication status"
        text(actions.current.map(value =>
          if (value.status.get == BlogPostStatus.PUBLISHED) i18n"Published" else i18n"Draft"
        )) {}
      }
      paragraph {
        classes = "post-author"
        val authorName = actions.current.map(_.writer.flatMap(_.displayName).filter(!_.isBlank).getOrElse(""))
        when(authorName.map(_.nonEmpty)) { text(authorName) {} }
        when(authorName.map(_.isEmpty)) { text(i18n"Editorial team") {} }
      }
      paragraph { classes = "post-tags"; text(actions.current.map(_.tagSummaries.map(_.name).mkString(", "))) {} }
      paragraph { text(actions.current.map(_.summary.get.getOrElse(""))) {} }
      div {
        classes = "editorial-controls"
        when(actions.links.map(_.exists(_.rel == "update"))) {
          routerLink(s"/editorial/posts/$id/edit") { text(i18n"Edit post") {} }
        }
        when(actions.links.map(_.exists(_.rel == "translation"))) {
          routerLink(s"/editorial/posts/$id/translations/de") { text(i18n"German translation") {} }
        }
        when(actions.links.map(_.exists(_.rel == "publish"))) {
          button(i18n"Publish") { buttonType("button"); disabled = actions.busy; onClick(_ => actions.run("publish")) }
        }
        when(actions.links.map(_.exists(_.rel == "retract"))) {
          button(i18n"Retract") { buttonType("button"); disabled = actions.busy; onClick(_ => actions.run("retract")) }
        }
        when(actions.links.map(_.exists(_.rel == "public"))) {
          routerLink(s"/posts/${initial.slug.get}") { text(i18n"Open public post") {} }
        }
      }
      when(actions.error.map(_ != 0)) {
        paragraph {
          role = "alert"
          text(actions.error.map(code =>
            code match {
              case 401 => i18n"Your session ended. Sign in again."
              case 403 => i18n"This action is no longer allowed. Reload to check your access."
              case 409 => i18n"The post changed. Reload before trying again."
              case _   => i18n"The action could not be confirmed. Reload to check the post."
            }
          )) {}
        }
        div {
          classes = "editorial-controls"
          routerLink("/account") { text(i18n"Your account") {} }
          button(i18n"Reload post") { buttonType("button"); onClick(_ => retry()) }
        }
      }
      when(actions.busy) { paragraph { role = "status"; text(i18n"Saving…") {} } }
      when(actions.current.map(_.cover.nonEmpty)) {
        Image.image {
          classes = "post-cover"
          Image.src = actions.current.map(_.cover.map(_.source).getOrElse(""))
          Image.alt = actions.current.map(_.coverAlt.get.getOrElse(""))
        }
      }
      dynamic(actions.current.map(value => new PostContent(value)))
      routerLink("/editorial") { text(i18n"Back to editorial") {} }
    }
  }
}
