package com.anjunar.blog.server.posts

import com.anjunar.blog.server.ApiProblems
import com.anjunar.blog.model.*
import com.anjunar.blog.rest.PostSearch
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.rs.BadRequestException

/** A post list's query, checked (chapters 14 and 22): `q` at most 100 characters without control characters, a status
  * (drafts only for editors; the public list is always the published posts), a sort, an offset and a limit, and a
  * language for the public list.
  */
final case class PostQuery(
    text: String,
    status: Option[BlogPostStatus],
    sort: String,
    offset: Int,
    limit: Int,
    locale: String
):

  /** The query's own address with another offset: the page links. */
  def pageUrl(path: String, start: Int): String =
    val parameters = Vector(
      Some("offset" -> start.toString),
      Some("limit"  -> limit.toString),
      Option.when(locale != BlogPost.DefaultLocale)("locale" -> locale),
      Option.when(text.nonEmpty)("q" -> text),
      status.map(value => "status" -> value.toString),
      Some("sort" -> sort)
    ).flatten
    path + parameters.map((name, value) => s"$name=${Urls.encode(value)}").mkString("?", "&", "")

  // #run
  /** The matching posts, a page of their rows in the language asked for, and how many match in all. */
  def run(using session: Session): (Vector[BlogPostSummary], Long) =
    val query = filtered(session.query[BlogPost])
    val posts = sorted(query).offset(offset).limit(limit).list
    val total = query.count
    val translations = Localization.publishedTranslations(posts, locale)
    val rows = posts.map { post =>
      val translated = translations.get(post.id.get)
      BlogPostSummary(
        id = post.id.get.toString,
        version = post.version.get,
        slug = post.slug.get,
        title = translated.map(_.title.get).getOrElse(post.title.get),
        summary = translated.map(_.summary.get).getOrElse(post.summary.get),
        status = post.status.get,
        publishedAt = post.publishedAt.get,
        contentLocale = translated.fold(BlogPost.DefaultLocale)(_.locale.get)
      )
    }
    (rows, total)
  // #run

  // #filtered
  private def filtered(query: Query[BlogPost]): Query[BlogPost] =
    val byStatus = status.fold(query)(value => query.where(_.status === value))
    if text.isEmpty then byStatus
    else
      val part = text
      if locale == BlogPost.DefaultLocale then
        byStatus.where(p => p.title.iincludesText(part) || p.slug.iincludesText(part) || p.summary.iincludesText(part))
      else
        // In German the published translation's title and summary count as well as the English ones.
        byStatus.where(p =>
          p.title.iincludesText(part) || p.slug.iincludesText(part) || p.summary.iincludesText(part) ||
            existsIn[BlogPostTranslation](t =>
              t.post.col === p.ref && t.published === true &&
                (t.title.iincludesText(part) || t.summary.iincludesText(part))
            )
        )

  private def sorted(query: Query[BlogPost]): Query[BlogPost] =
    val primary = sort match
      case "title"      => query.orderBy(p => lower(p.title.col).asc)
      case "title-desc" => query.orderBy(p => lower(p.title.col).desc)
      case "oldest"     => query.orderBy(p => when(p.publishedAt.isEmpty, 1).otherwise(0).asc).orderBy(_.publishedAt.asc)
      case _            => query.orderBy(p => when(p.publishedAt.isEmpty, 1).otherwise(0).asc).orderBy(_.publishedAt.desc)
    primary.orderBy(_.id.asc)
  // #filtered

object PostQuery:

  val Sorts = Set("newest", "oldest", "title", "title-desc")

  def parse(search: PostSearch, editorial: Boolean): PostQuery =
    val text = search.query.getOrElse("").trim
    if text.length > 100 || text.exists(Character.isISOControl) then
      ApiProblems.answer(400, "q must contain at most 100 characters and no control characters")
    val selected = search.status.getOrElse("") match
      case ""                   => None
      case "DRAFT" if editorial => Some(BlogPostStatus.DRAFT)
      case "PUBLISHED"          => Some(BlogPostStatus.PUBLISHED)
      case _                    => ApiProblems.answer(400, "Invalid status filter")
    val sort = search.sort.filter(_.nonEmpty).getOrElse(if editorial then "title" else "newest")
    if !Sorts.contains(sort) then ApiProblems.answer(400, "Invalid sort order")
    val offset = search.offset.getOrElse("0").toIntOption.filter(_ >= 0)
      .getOrElse(ApiProblems.answer(400, "offset must be a nonnegative integer"))
    val limit = search.limit.getOrElse("20").toIntOption.filter(value => value >= 1 && value <= 100)
      .getOrElse(ApiProblems.answer(400, "limit must be between 1 and 100"))
    val locale = Localization.parse(search.locale)
    PostQuery(
      text,
      if editorial then selected else Some(BlogPostStatus.PUBLISHED),
      sort,
      offset,
      limit,
      if editorial then BlogPost.DefaultLocale else locale
    )

/** Percent-encoding for query parameters, as `encodeURIComponent` does. */
object Urls:
  def encode(value: String): String =
    val bytes = value.getBytes(java.nio.charset.StandardCharsets.UTF_8)
    val out   = new StringBuilder
    bytes.foreach { b =>
      val c = (b & 0xff).toChar
      if (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || "-_.!~*'()".indexOf(c) >= 0 then
        out.append(c)
      else out.append(f"%%${b & 0xff}%02X")
    }
    out.toString
