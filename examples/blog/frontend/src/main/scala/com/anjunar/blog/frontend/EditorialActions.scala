package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogPost, Link}
import com.anjunar.scalaee.property.Property
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success, Try}

/** Publishing and retracting a post from its preview. Only the actions the post's links offer are taken. */
final class EditorialActions(initial: BlogPost, api: BlogApi)(using ExecutionContext) {
  val current: Property[BlogPost]    = Property(initial)
  val links: Property[Vector[Link]]  = Property(initial.links)
  val busy: Property[Boolean]        = Property(false)
  val error: Property[Int]           = Property(0)
  private var disposed               = false

  def offers(relation: String): Boolean = links.get.exists(_.rel == relation)

  def run(relation: String): Unit =
    if (!busy.get && !disposed && offers(relation)) {
      val post = current.get
      busy.set(true)
      error.set(0)
      val call: Future[BlogPost] =
        if (relation == "publish") api.changing(api.editorial(_.publish(post)))
        else api.changing(api.editorial(_.retract(post)))
      Future.fromTry(Try(call)).flatten.onComplete { result =>
        if (!disposed) {
          result match {
            case Success(updated) =>
              current.set(updated)
              links.set(updated.links)
            case Failure(failure) =>
              // Never keep offering an action after its advertised state proved stale.
              links.set(Vector.empty)
              error.set(HttpFailure.status(failure))
          }
          busy.set(false)
        }
      }
    }

  def dispose(): Unit = disposed = true
}
