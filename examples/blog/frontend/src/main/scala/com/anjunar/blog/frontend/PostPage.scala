package com.anjunar.blog.frontend

import com.anjunar.blog.model.BlogPost
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.statement.when
import com.anjunar.scalaee.ui.html.Image
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.statement.foreach
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.html.ElementComponent

/** A published post as a reader sees it, in the language the server answered in. */
final class PostPage(post: BlogPost, requestedLocale: String = "en") extends ElementComponent {
  val tagName = "article"

  override def compose(): Unit = {
    import com.anjunar.scalaee.ui.html.AttributeDsl.{setAttribute as attr}
    PageHead.current(using this).foreach(head => head.bind(PageHead.article(head.origin, post)*)(using this))
    render(this) {
      classes = "post-detail"
      ariaLabelledBy = "post-title"
      routerLink("/") { text(i18n"Back to latest posts") {} }
      paragraph {
        classes = "post-date"
        text(post.publishedAt.get.fold("")(_.toString.take(10))) {}
      }
      if (requestedLocale != post.contentLocale) {
        paragraph {
          classes = "translation-fallback";
          text(i18n"This article is available in English. A German translation has not been published yet.") {}
        }
      }
      heading(1) { id = "post-title"; lang = post.contentLocale; text(post.title) {} }
      paragraph {
        classes = "post-author"
        post.writer.flatMap(_.displayName).filter(!_.isBlank) match {
          case Some(name) => text(name) {}
          case None       => text(i18n"Editorial team") {}
        }
      }
      div {
        classes = "post-tags"
        post.tagSummaries.foreach(tag => paragraph { classes = "post-tag"; text(tag.name) {} })
      }
      post.summary.get.filter(_.nonEmpty).foreach { summary =>
        paragraph { classes = "detail-summary"; lang = post.contentLocale; text(summary) {} }
      }
      post.cover.foreach { cover =>
        Image.image {
          classes = "post-cover"
          Image.src = cover.source
          Image.alt = post.coverAlt.get.getOrElse("")
          attr("width", cover.width.toString)
          attr("height", cover.height.toString)
        }
      }
      child(new PostContent(post.content, post.contentFormat)) { lang = post.contentLocale }
    }
  }
}
