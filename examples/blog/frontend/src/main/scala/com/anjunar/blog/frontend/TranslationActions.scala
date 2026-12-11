package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogPost, BlogPostTranslation, Link}
import com.anjunar.scalaee.orm.Ref
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.forms.ServerViolation
import com.anjunar.scalaee.ui.rest.ServerViolations
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success, Try}

/** Saving, publishing and retracting a post's German translation. */
final class TranslationActions(post: BlogPost, val translation: BlogPostTranslation, api: BlogApi)(using
    ExecutionContext
) {
  // The translation belongs to its post; the server answers without the reference, which validation asks for.
  translation.post.set(Ref[BlogPost](post.id.get))

  private def snapshotOf(value: BlogPostTranslation): Seq[Any] =
    Seq(value.title.get, value.summary.get.filter(_.nonEmpty), value.content.get)

  val links: Property[Vector[Link]]              = Property(translation.links)
  val busy: Property[Boolean]                    = Property(false)
  val blocked: Property[Boolean]                 = Property(false)
  private var baseline                           = snapshotOf(translation)
  val dirty: Property[Boolean]                   = Property(false)
  val notice: Property[SaveNotice]               = Property(SaveNotice.Idle)
  val violations: Property[Seq[ServerViolation]] = Property(Seq.empty)
  val generalError: Property[String]             = Property("")
  private var disposed                           = false

  private def changed(): Unit = {
    dirty.set(snapshotOf(translation) != baseline)
    if (notice.get == SaveNotice.Saved || notice.get == SaveNotice.NewerEdits) notice.set(SaveNotice.Idle)
  }

  private val subscriptions: Seq[Subscription] = Seq(
    translation.title.onChange((_, _) => changed()),
    translation.summary.onChange((_, _) => changed()),
    translation.content.onChange((_, _) => changed())
  )

  def save(): Unit = run(if (translation.version.get < 0) "create" else "update")

  def run(relation: String): Unit = {
    if (disposed || busy.get || blocked.get) return
    val saving = relation == "create" || relation == "update"
    if (!saving && dirty.get) return
    if (!links.get.exists(_.rel == relation)) return
    val submitted = snapshotOf(translation)
    val body      = BlogJsonClient.mapper.read[BlogPostTranslation](BlogJsonClient.mapper.write(translation))
    busy.set(true)
    notice.set(SaveNotice.Idle)
    violations.set(Seq.empty)
    generalError.set("")
    val call: Future[BlogPostTranslation] = relation match {
      case "create"  => api.changing(api.translations(_.create(post, body)))
      case "update"  => api.changing(api.translations(_.save(post, translation, body)))
      case "publish" => api.changing(api.translations(_.publish(post, translation)))
      case _         => api.changing(api.translations(_.retract(post, translation)))
    }
    Future.fromTry(Try(call)).flatten.onComplete { result =>
      if (!disposed) {
        result match {
          case Success(saved) =>
            merge(saved, submitted)
            links.set(saved.links)
            dirty.set(snapshotOf(translation) != baseline)
            notice.set(if (dirty.get) SaveNotice.NewerEdits else SaveNotice.Saved)
          case Failure(error) =>
            val fields = ServerViolations.of(error).getOrElse(Seq.empty)
            val names  = Seq("title", "summary", "content")
            def index(violation: ServerViolation): Int = violation.path match {
              case Seq(name: String) => names.indexOf(name)
              case _                 => -1
            }
            generalError.set(fields.filter(index(_) < 0).map(_.message).mkString(" "))
            violations.set(fields.filter { value =>
              val at = index(value)
              at >= 0 && submitted(at) == snapshotOf(translation)(at)
            })
            val status = HttpFailure.status(error)
            blocked.set(status != 400)
            notice.set(status match {
              case 400 => SaveNotice.Invalid
              case 409 => SaveNotice.Conflict
              case 401 => SaveNotice.SignedOut
              case 403 => SaveNotice.Forbidden
              case _   => SaveNotice.Unconfirmed
            })
        }
        busy.set(false)
      }
    }
  }

  private def merge(saved: BlogPostTranslation, submitted: Seq[Any]): Unit = {
    val now = snapshotOf(translation)
    if (now(0) == submitted(0)) translation.title.set(saved.title.get)
    if (now(1) == submitted(1)) translation.summary.set(saved.summary.get)
    if (now(2) == submitted(2)) translation.content.set(saved.content.get)
    translation.id.set(saved.id.get)
    translation.version.set(saved.version.get)
    translation.published.set(saved.published.get)
    translation.links = saved.links
    baseline = snapshotOf(saved)
  }

  def dispose(): Unit = {
    disposed = true
    subscriptions.foreach(_.close())
  }
}
