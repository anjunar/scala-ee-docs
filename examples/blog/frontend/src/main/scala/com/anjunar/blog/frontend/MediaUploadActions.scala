package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogPost, Media, MediaSummary}
import com.anjunar.scalaee.orm.Ref
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.rs.client.Cancellation
import java.util.UUID
import org.scalajs.dom
import scala.concurrent.{ExecutionContext, Future}
import scala.scalajs.js
import scala.scalajs.js.typedarray.Int8Array
import scala.util.{Failure, Success, Try}

/** Uploads of images: the file's bytes to the editorial media resource, a JPEG or PNG of at most 5 MiB. */
object MediaUpload {
  def send(api: BlogApi, file: dom.File, signal: dom.AbortSignal)(using ExecutionContext): Future[MediaSummary] =
    if (!Set("image/jpeg", "image/png").contains(file.`type`)) Future.failed(new HttpFailure(415))
    else if (file.size < 1 || file.size > 5 * 1024 * 1024) Future.failed(new HttpFailure(413))
    else {
      val cancellation = new Cancellation
      signal.addEventListener("abort", (_: dom.Event) => cancellation.cancel())
      file.arrayBuffer().toFuture.flatMap { buffer =>
        val bytes = new Int8Array(buffer).toArray
        api.changing(api.media(_.upload(file.`type`, Some(file.name), bytes), cancellation))
      }.map { media =>
        require(media.width > 0 && media.height > 0 && media.byteSize > 0, "Missing image metadata")
        media
      }
    }
}

/** The post's cover image: uploaded, shown, removed. The post refers to it by id; `preview` describes it. */
final class MediaUploadActions(post: BlogPost, api: BlogApi)(using ExecutionContext) {
  val busy: Property[Boolean]                 = Property(false)
  val error: Property[Option[Int]]            = Property(None)
  val preview: Property[Option[MediaSummary]] = Property(post.cover)
  private var generation                      = 0
  private var disposed                        = false
  private var pending: Option[dom.AbortController] = None

  def upload(file: dom.File): Unit = {
    if (disposed || busy.get) return
    generation += 1
    val request    = generation
    val controller = new dom.AbortController()
    pending = Some(controller)
    busy.set(true); error.set(None)
    Future.fromTry(Try(MediaUpload.send(api, file, controller.signal))).flatten.onComplete {
      case Success(media) if !disposed && request == generation =>
        post.coverImage.set(Ref[Media](UUID.fromString(media.id)))
        preview.set(Some(media))
        pending = None
        busy.set(false)
      case Failure(failure) if !disposed && request == generation =>
        error.set(Some(failure match {
          case value: HttpFailure => value.status
          case other              => HttpFailure.status(other) match { case 503 => 0; case status => status }
        }))
        pending = None
        busy.set(false)
      case _ => ()
    }
  }

  /** The cover the server saved, after a save. */
  def saved(cover: Option[MediaSummary]): Unit = if (!busy.get) preview.set(cover)

  def clear(): Unit = {
    cancel()
    post.coverImage.set(Ref.empty)
    preview.set(None)
    error.set(None)
  }

  private def cancel(): Unit = {
    generation += 1
    pending.foreach(_.abort())
    pending = None
    busy.set(false)
  }

  def dispose(): Unit = { disposed = true; cancel() }
}
