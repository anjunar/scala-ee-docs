package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogPost, ContentFormat, Link}
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.forms.ServerViolation
import com.anjunar.scalaee.ui.rest.ServerViolations
import java.util.UUID
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success, Try}

/** What an editor can change of a post, compared to tell whether it changed. */
final case class PostSnapshot(
    slug: String,
    title: String,
    content: String,
    contentFormat: ContentFormat,
    summary: Option[String],
    coverAlt: Option[String],
    authorId: Option[UUID],
    tagIds: Set[UUID],
    coverImageId: Option[UUID]
) {
  def value(name: String): Option[Any] = name match {
    case "slug"          => Some(slug)
    case "title"         => Some(title)
    case "content"       => Some(content)
    case "contentFormat" => Some(contentFormat)
    case "summary"       => Some(summary)
    case "coverAlt"      => Some(coverAlt)
    case "coverImage"    => Some(coverImageId)
    case "author"        => Some(authorId)
    case "tags"          => Some(tagIds)
    case _               => None
  }
}

object PostSnapshot {
  def of(post: BlogPost): PostSnapshot = PostSnapshot(
    post.slug.get,
    post.title.get,
    post.content.get,
    post.contentFormat.get,
    post.summary.get.filter(_.nonEmpty),
    post.coverAlt.get.filter(_.nonEmpty),
    post.author.get.id,
    post.tags.snapshot.flatMap(_.id).toSet,
    post.coverImage.get.id
  )
}

/** Saving a post from the editor. The whole post goes to the server (create, or save at the version read); the answer
  * is merged back into the form's model, field by field, where the editor did not change the field meanwhile.
  */
final class PostEditorActions(val post: BlogPost, api: BlogApi)(using ExecutionContext) {
  import SaveNotice.*

  val links: Property[Vector[Link]]                 = Property(post.links)
  val busy: Property[Boolean]                       = Property(false)
  val blocked: Property[Boolean]                    = Property(false)
  private var baseline                              = PostSnapshot.of(post)
  val dirty: Property[Boolean]                      = Property(false)
  val notice: Property[SaveNotice]                  = Property(Idle)
  val violations: Property[Seq[ServerViolation]]    = Property(Seq.empty)
  val generalError: Property[String]                = Property("")
  private var disposed                              = false
  private var savedHandlers: Seq[BlogPost => Unit]  = Nil

  def isNew: Boolean = post.version.get < 0

  private def changed(): Unit = {
    dirty.set(PostSnapshot.of(post) != baseline)
    if (notice.get == Saved || notice.get == NewerEdits) notice.set(Idle)
  }

  private val subscriptions: Seq[Subscription] = Seq(
    post.slug.onChange((_, _) => changed()),
    post.title.onChange((_, _) => changed()),
    post.content.onChange((_, _) => changed()),
    post.contentFormat.onChange((_, _) => changed()),
    post.summary.onChange((_, _) => changed()),
    post.coverAlt.onChange((_, _) => changed()),
    post.author.onChange((_, _) => changed()),
    post.coverImage.onChange((_, _) => changed()),
    post.tags.onChange(_ => changed())
  )

  /** Runs after each accepted save, with the server's post. */
  def onSaved(handler: BlogPost => Unit): Unit = savedHandlers :+= handler

  def save(onSaved: () => Unit): Unit = {
    if (disposed || busy.get || blocked.get) return
    val creating = isNew
    if (!creating && !links.get.exists(_.rel == "update")) return
    val submitted = PostSnapshot.of(post)
    // #save
    // The document as it is now: later keystrokes belong to the next save.
    val body = BlogJsonClient.mapper.read[BlogPost](BlogJsonClient.mapper.write(post))
    busy.set(true)
    notice.set(Idle)
    violations.set(Seq.empty)
    generalError.set("")
    val call: Future[BlogPost] =
      if (creating) api.changing(api.editorial(_.create(body)))
      else api.changing(api.editorial(_.save(body, body)))
    // #save
    Future.fromTry(Try(call)).flatten.onComplete { result =>
      if (!disposed) {
        result match {
          case Success(saved) =>
            merge(saved, submitted)
            links.set(saved.links)
            dirty.set(PostSnapshot.of(post) != baseline)
            blocked.set(!saved.links.exists(_.rel == "update"))
            notice.set(if (dirty.get) NewerEdits else Saved)
            busy.set(false)
            savedHandlers.foreach(_(saved))
            onSaved()
          case Failure(error) =>
            val fields = ServerViolations.of(error).getOrElse(Seq.empty)
            val current = PostSnapshot.of(post)
            def named(violation: ServerViolation): Option[String] = violation.path match {
              case Seq(name: String) if submitted.value(name).nonEmpty => Some(name)
              case _                                                    => None
            }
            violations.set(fields.filter(value => named(value).exists(name => submitted.value(name) == current.value(name))))
            generalError.set(fields.filter(named(_).isEmpty).map(_.message).mkString(" "))
            val status        = HttpFailure.status(error)
            val fieldConflict = status == 409 && fields.exists(_.path == Seq("slug"))
            val retryable     = status == 400 || fieldConflict
            blocked.set(!retryable)
            notice.set(if (retryable) Invalid
            else status match {
              case 409 => Conflict
              case 401 => SignedOut
              case 403 => Forbidden
              case _   => Unconfirmed
            })
            busy.set(false)
        }
      }
    }
  }

  private def merge(saved: BlogPost, submitted: PostSnapshot): Unit = {
    val now = PostSnapshot.of(post)
    if (now.slug == submitted.slug) post.slug.set(saved.slug.get)
    if (now.title == submitted.title) post.title.set(saved.title.get)
    if (now.content == submitted.content) post.content.set(saved.content.get)
    if (now.contentFormat == submitted.contentFormat) post.contentFormat.set(saved.contentFormat.get)
    if (now.summary == submitted.summary) post.summary.set(saved.summary.get)
    if (now.coverAlt == submitted.coverAlt) post.coverAlt.set(saved.coverAlt.get)
    if (now.authorId == submitted.authorId) post.author.set(saved.author.get)
    if (now.tagIds == submitted.tagIds) post.tags.setAll(saved.tags.snapshot)
    if (now.coverImageId == submitted.coverImageId) post.coverImage.set(saved.coverImage.get)
    post.id.set(saved.id.get)
    post.version.set(saved.version.get)
    post.status.set(saved.status.get)
    post.publishedAt.set(saved.publishedAt.get)
    post.writer = saved.writer
    post.tagSummaries = saved.tagSummaries
    post.cover = saved.cover
    post.links = saved.links
    baseline = PostSnapshot.of(saved)
  }

  def dispose(): Unit = {
    disposed = true
    subscriptions.foreach(_.close())
  }
}
