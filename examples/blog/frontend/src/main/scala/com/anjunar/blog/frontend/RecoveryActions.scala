package com.anjunar.blog.frontend

import com.anjunar.blog.model.{EmailRequest, RecoveryResult, TokenPasswordRequest}
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.reflection.annotation.reflect
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success}

/** The fields of the account links' forms: an address to send a link to, or the new password a link sets. */
@reflect
final class RecoveryFields {
  val email: Property[String]    = Property("")
  val password: Property[String] = Property("")
}

/** Asks for a registration or reset link, or uses one (`endpoint`: register, forgot-password, confirm, reset-password).
  * The link's token is kept only until it was used.
  */
final class RecoveryActions(endpoint: String, initialToken: Option[String], api: BlogApi)(using ExecutionContext) {
  val fields                  = new RecoveryFields()
  val busy: Property[Boolean] = Property(false)
  val done: Property[Boolean] = Property(false)
  val error: Property[Int]    = Property(0)
  private var token           = initialToken
  private var disposed        = false

  private def send(): Future[RecoveryResult] = {
    val email    = EmailRequest(fields.email.get)
    val password = token.map(value => TokenPasswordRequest(value, fields.password.get))
    endpoint match {
      case "register"        => api.changing(api.auth(_.register(email)))
      case "forgot-password" => api.changing(api.auth(_.forgotPassword(email)))
      case "confirm"         => api.changing(api.auth(_.confirm(password.get)))
      case "reset-password"  => api.changing(api.auth(_.resetPassword(password.get)))
      case _                 => Future.failed(new IllegalArgumentException("Unexpected account link"))
    }
  }

  def submit(): Unit =
    if (!busy.get && !done.get && !disposed) {
      busy.set(true)
      error.set(0)
      val pending = send()
      fields.password.set("")
      pending.onComplete { result =>
        if (!disposed) {
          result match {
            case Success(_)       => done.set(true); token = None
            case Failure(failure) => error.set(HttpFailure.status(failure))
          }
          busy.set(false)
        }
      }
    }

  def requestAgain(): Unit = if (!busy.get && !disposed) { done.set(false); error.set(0) }

  def dispose(): Unit = {
    disposed = true
    token = None
    fields.password.set("")
  }
}
