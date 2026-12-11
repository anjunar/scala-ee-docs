package com.anjunar.blog.server.web

import java.time.Instant
import java.util.UUID

import com.anjunar.blog.model.*
import com.anjunar.blog.server.{ApiProblems, ServerConfig}
import com.anjunar.blog.server.posts.Localization
import com.anjunar.scalaee.cdi.inject.Inject
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.cdi.CurrentSession
import com.anjunar.scalaee.rs.{GET, Path, PathParam, Produces}
import com.anjunar.scalaee.rs.core.Response

/** A published page as the sitemap and the feeds list it (the original's `PublishedPage`). */
final case class PublishedPage(
    id: UUID,
    slug: String,
    locale: String,
    title: String,
    summary: Option[String],
    published: Instant,
    changed: Option[Instant]
):
  def path: String     = s"/$locale/posts/$slug"
  def updated: Instant = changed.filter(_.isAfter(published)).getOrElse(published)

/** The sitemap, the Atom feeds and robots.txt (chapter 20), written as text: no XML library on Node.js. */
object Discovery:
  private val SitemapNs = "http://www.sitemaps.org/schemas/sitemap/0.9"
  private val AtomNs    = "http://www.w3.org/2005/Atom"

  def pages(locale: Option[String], limit: Int)(using session: Session): Vector[PublishedPage] =
    val posts = session.query[BlogPost]
      .where(_.status === BlogPostStatus.PUBLISHED)
      .orderBy(_.publishedAt.desc)
      .orderBy(_.id.asc)
      .limit(limit)
      .list
      .toVector
    val german = Localization.publishedTranslations(posts, "de")
    posts.flatMap { post =>
      val published = post.publishedAt.get.getOrElse(post.updatedAt.get)
      val source = PublishedPage(post.id.get, post.slug.get, "en", post.title.get, post.summary.get, published, Some(post.updatedAt.get))
      val translated = german.get(post.id.get).map { t =>
        val changed = Seq(post.updatedAt.get, t.updatedAt.get).max
        PublishedPage(post.id.get, post.slug.get, "de", t.title.get, t.summary.get, published, Some(changed))
      }
      locale match
        case Some("en") => Vector(source)
        case Some("de") => translated.toVector
        case _          => Vector(source) ++ translated
    }

  def sitemap(origin: String)(using Session): String =
    val all = pages(None, 5001)
    if all.count(_.locale == "en") > 5000 then
      ApiProblems.answer(503, "This tutorial sitemap supports at most 5000 published posts")
    val entries = Seq("/en" -> None, "/de" -> None) ++ all.map(page => page.path -> page.changed)
    val urls = entries.map { (path, changed) =>
      s"<url><loc>${xml(origin + path)}</loc>${changed.fold("")(c => s"<lastmod>$c</lastmod>")}</url>"
    }
    s"""<?xml version="1.0" encoding="UTF-8"?><urlset xmlns="$SitemapNs">${urls.mkString}</urlset>"""

  def feed(origin: String, rawLocale: String)(using Session): String =
    val locale  = Localization.parse(Some(rawLocale))
    val entries = pages(Some(locale), 20)
    val self    = s"$origin/$locale/feed.xml"
    val updated = entries.map(_.updated).sorted.lastOption.getOrElse(Instant.EPOCH)
    val items = entries.map { page =>
      s"""<entry><id>urn:uuid:${page.id}</id><title>${xml(page.title)}</title>""" +
        s"""<link rel="alternate" href="${xml(origin + page.path)}"/>""" +
        s"""<published>${page.published}</published><updated>${page.updated}</updated>""" +
        s"""<summary type="text">${xml(page.summary.getOrElse(page.title))}</summary></entry>"""
    }
    s"""<?xml version="1.0" encoding="UTF-8"?><feed xmlns="$AtomNs" xml:lang="$locale">""" +
      s"""<id>${xml(self)}</id><title>Anjunar Journal</title><updated>$updated</updated>""" +
      s"""<author><name>Anjunar Journal</name></author>""" +
      s"""<link rel="self" href="${xml(self)}"/><link rel="alternate" href="${xml(s"$origin/$locale")}"/>""" +
      items.mkString + "</feed>"

  def robots(origin: String): String = s"User-agent: *\nAllow: /\nSitemap: $origin/sitemap.xml\n"

  /** XML text: the five entities escaped, characters XML does not allow replaced. */
  def xml(value: String): String =
    val result = new StringBuilder
    var at     = 0
    while at < value.length do
      val code = value.codePointAt(at)
      at += Character.charCount(code)
      val valid = code == 9 || code == 10 || code == 13 || (code >= 0x20 && code <= 0xd7ff) ||
        (code >= 0xe000 && code <= 0xfffd) || (code >= 0x10000 && code <= 0x10ffff)
      code match
        case '&'  => result ++= "&amp;"
        case '<'  => result ++= "&lt;"
        case '>'  => result ++= "&gt;"
        case '"'  => result ++= "&quot;"
        case '\'' => result ++= "&apos;"
        case _    => result.appendAll(Character.toChars(if valid then code else 0xfffd))
    result.toString

/** The same documents under `/service/discovery`, as the original had them; the site's paths answer them too. */
@Path("/discovery")
class DiscoveryResource @Inject() (current: CurrentSession, config: ServerConfig):

  private def text(body: String, mediaType: String): Response =
    Response.ok(body, mediaType).build()

  @GET
  @Path("/sitemap")
  @Produces("application/xml")
  def sitemap(): Response =
    given Session = current.get
    text(Discovery.sitemap(config.publicOrigin), "application/xml; charset=UTF-8")

  @GET
  @Path("/feed/{locale}")
  @Produces("application/atom+xml")
  def feed(@PathParam("locale") locale: String): Response =
    given Session = current.get
    text(Discovery.feed(config.publicOrigin, locale), "application/atom+xml; charset=UTF-8")

  @GET
  @Path("/robots")
  @Produces("text/plain")
  def robots(): Response = text(Discovery.robots(config.publicOrigin), "text/plain; charset=UTF-8")
