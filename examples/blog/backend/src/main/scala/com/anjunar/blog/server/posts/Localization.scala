package com.anjunar.blog.server.posts

import com.anjunar.blog.server.ApiProblems
import java.util.UUID

import com.anjunar.blog.model.*
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.rs.BadRequestException

/** The languages of a post (chapter 21): English is the post's own text; German is its translation, shown to a reader
  * only while the post and the translation are both published.
  */
object Localization:

  /** `en` or `de`; nothing is English; anything else is a bad request. */
  def parse(value: Option[String]): String = value.map(_.trim).filter(_.nonEmpty).getOrElse(BlogPost.DefaultLocale) match
    case locale @ ("en" | "de") => locale
    case _                      => ApiProblems.answer(400, "locale must be en or de")

  /** The published translations of `posts` in `locale`, by post id; none for English. */
  def publishedTranslations(posts: Seq[BlogPost], locale: String)(using session: Session): Map[UUID, BlogPostTranslation] =
    if locale == BlogPost.DefaultLocale || posts.isEmpty then Map.empty
    else
      val refs = posts.map(post => Ref.of(post))
      session.query[BlogPostTranslation]
        .where(t => t.post.isIn(refs) && t.locale === locale && t.published === true)
        .list
        .flatMap(t => t.post.get.id.map(_ -> t))
        .toMap

  /** The translation of `post`, published or not. */
  def translationOf(post: BlogPost)(using session: Session): Option[BlogPostTranslation] =
    session.query[BlogPostTranslation]
      .where(t => t.post.is(post) && t.locale === BlogPostTranslation.Locale)
      .option

  /** Puts the published translation's texts on a published post for a reader who asked for `locale`, and names the
    * languages the post can be read in. The post is only read, never saved, in this request.
    */
  def select(post: BlogPost, locale: String)(using session: Session): Unit =
    val translation = if post.published then translationOf(post).filter(_.published.get) else None
    post.availableLocales = BlogPost.DefaultLocale +: translation.map(_.locale.get).toVector
    translation.filter(_ => locale != BlogPost.DefaultLocale).foreach { t =>
      post.title.set(t.title.get)
      post.summary.set(t.summary.get)
      post.content.set(t.content.get)
      post.contentFormat.set(ContentFormat.MARKDOWN)
      post.contentLocale = t.locale.get
    }
