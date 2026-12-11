package com.anjunar.blog.server.media

import java.net.URLDecoder
import java.nio.charset.StandardCharsets.UTF_8
import java.time.Instant
import java.util.UUID

import scala.concurrent.Future

import com.anjunar.blog.model.*
import com.anjunar.blog.rest.EditorialMediaApi
import com.anjunar.blog.server.ApiProblems
import com.anjunar.blog.server.posts.PostViews
import com.anjunar.blog.server.security.Caller
import com.anjunar.scalaee.cdi.context.RequestScoped
import com.anjunar.scalaee.cdi.inject.Inject
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.cdi.CurrentSession
import com.anjunar.scalaee.rs.{GET, NotFoundException, Path, PathParam, Produces}
import com.anjunar.scalaee.rs.core.Response

/** Who may use an upload, and the uploads no post uses any more (the original's `MediaLifecycle`). */
@RequestScoped
class MediaLifecycle @Inject() (caller: Caller):

  def create(image: DecodedImage, encodedName: Option[String])(using session: Session): Media =
    val owner = caller.requireAdmin().accountId
    cleanup(Instant.now().minusSeconds(86400), Some(owner), 20)
    val decoded =
      try URLDecoder.decode(encodedName.getOrElse(""), UTF_8)
      catch case _: IllegalArgumentException => ""
    val name = decoded.replace('\\', '/').split('/').lastOption.getOrElse("").filterNot(Character.isISOControl).trim.take(80)
    val media = new Media
    media.name.set(if name.nonEmpty then name else "Uploaded image")
    media.contentType.set(image.contentType)
    media.width.set(image.width)
    media.height.set(image.height)
    media.byteSize.set(image.bytes.length.toLong)
    media.createdAt.set(Instant.now())
    media.ownerId.set(owner)
    session.save(media)
    val data = new MediaData
    data.media.set(Ref.of(media))
    data.data.set(image.bytes)
    session.save(data)
    media

  /** A post or a translation shows it; `publishedOnly`: one a reader can open. */
  def referenced(media: Media, publishedOnly: Boolean = false)(using session: Session): Boolean =
    val posts = session.query[BlogPost].where(p => p.coverImage.is(media) || p.inlineMedia.includes(media))
    val translations = session.query[BlogPostTranslation].where(_.inlineMedia.includes(media))
    if !publishedOnly then posts.exists || translations.exists
    else
      posts.where(_.status === BlogPostStatus.PUBLISHED).exists ||
      translations.where(_.published === true).limit(50).list.exists(t =>
        t.post.get.id.flatMap(id => session.find[BlogPost](id)).exists(_.published)
      )

  /** An administrator uses their own uploads and those a post shows already. */
  def canUse(media: Media)(using Session): Boolean =
    caller.admin && (caller.principal.exists(_.accountId == media.ownerId.get) || referenced(media))

  /** Removes uploads older than `cutoff` that nothing shows, at most `limit`; each is checked again under its lock. */
  def cleanup(cutoff: Instant, owner: Option[UUID], limit: Int)(using session: Session): Int =
    require(limit >= 1 && limit <= 100, "Cleanup batch must be between 1 and 100")
    val candidates = session.query[Media]
      .where(m => m.createdAt < cutoff)
      .orderBy(_.createdAt.asc)
      .limit(limit * 4)
      .list
      .filter(m => owner.forall(_ == m.ownerId.get))
    var removed = 0
    candidates.iterator.takeWhile(_ => removed < limit).foreach { candidate =>
      session.find[Media](candidate.id.get, LockWait.Wait).foreach { current =>
        if !referenced(current) then
          session.deleteWhere[MediaData](_.media.is(current))
          session.delete(current)
          removed += 1
      }
    }
    removed

/** The editors' uploads: JPEG or PNG, checked and stripped of metadata. */
class EditorialMediaResource @Inject() (current: CurrentSession, caller: Caller, lifecycle: MediaLifecycle)
    extends EditorialMediaApi:

  override def upload(contentType: String, name: Option[String], body: Array[Byte]): Future[MediaSummary] =
    given Session = current.get
    caller.requireAdmin()
    val image = ImageContent.read(Option(body).getOrElse(Array.emptyByteArray), contentType)
    Future.successful(PostViews.media(lifecycle.create(image, name)))

/** An upload's bytes: for everyone once a published post shows it, before that for the editors. */
@Path("/media")
class MediaResource @Inject() (current: CurrentSession, lifecycle: MediaLifecycle):

  @GET
  @Path("/{id}")
  @Produces("image/jpeg", "image/png")
  def image(@PathParam("id") rawId: String): Response =
    given session: Session = current.get
    val id =
      try UUID.fromString(rawId)
      catch case _: IllegalArgumentException => throw new NotFoundException()
    val media = session.find[Media](id).getOrElse(throw new NotFoundException())
    if !lifecycle.referenced(media, publishedOnly = true) && !lifecycle.canUse(media) then throw new NotFoundException()
    val data = session.query[MediaData].where(_.media.is(media)).option.getOrElse(throw new NotFoundException())
    Response.ok(data.data.get, media.contentType.get)
      .header("Content-Length", data.data.get.length)
      .header("Content-Disposition", "inline")
      .build()
