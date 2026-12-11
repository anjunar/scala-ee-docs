package com.anjunar.blog.frontend

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.forms.ServerViolation
import com.anjunar.scalaee.ui.rest.ServerViolations
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success, Try}

/** One save of a catalogue entry (an author's public name, a tag): busy while it runs, the server's field violations
  * on 400 or a field's conflict, blocked after any other failure until the page is reloaded.
  */
final class MetadataSave[T](send: () => Future[T], accepted: T => Unit)(using ExecutionContext) {
  val busy: Property[Boolean]                = Property(false)
  val blocked: Property[Boolean]             = Property(false)
  val error: Property[Option[Int]]           = Property(None)
  val fields: Property[Seq[ServerViolation]] = Property(Seq.empty)
  private var disposed                       = false

  def apply(): Unit = {
    if (disposed || busy.get || blocked.get) return
    busy.set(true); error.set(None); fields.set(Seq.empty)
    Future.fromTry(Try(send())).flatten.onComplete {
      case Success(value) if !disposed   => busy.set(false); accepted(value)
      case Failure(failure) if !disposed =>
        val errors = ServerViolations.of(failure).getOrElse(Seq.empty)
        fields.set(errors)
        val status = HttpFailure.status(failure)
        error.set(Some(status))
        blocked.set(status != 400 && !(status == 409 && errors.nonEmpty))
        busy.set(false)
      case _ => ()
    }
  }

  def dispose(): Unit = { disposed = true }
}
