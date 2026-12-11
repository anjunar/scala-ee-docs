package com.anjunar.blog.frontend

import com.anjunar.blog.model.{LoginRequest, SessionState}
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.reflection.annotation.reflect
import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success}

/** The sign-in form's fields; the password is cleared as soon as it was sent. */
@reflect
final class LoginCredentials {
  val email: Property[String]    = Property("")
  val password: Property[String] = Property("")
}

final class AccountActions(initial: SessionState, api: BlogApi)(using ExecutionContext) {
  val credentials                     = new LoginCredentials()
  val session: Property[SessionState] = Property(initial)
  val busy: Property[Boolean]         = Property(false)
  val error: Property[Int]            = Property(0)
  private var disposed                = false

  def signIn(): Unit = {
    val request = LoginRequest(credentials.email.get, credentials.password.get)
    run(api.changing(api.auth(_.login(request))))
  }

  def signOut(): Unit = run(api.changing(api.auth(_.logout())))

  private def run(operation: => Future[SessionState]): Unit =
    if (!busy.get && !disposed) {
      busy.set(true)
      error.set(0)
      val pending = operation
      credentials.password.set("")
      pending.onComplete { result =>
        if (!disposed) {
          result match {
            case Success(state)   => session.set(api.remember(state))
            case Failure(failure) => error.set(HttpFailure.status(failure))
          }
          busy.set(false)
        }
      }
    }

  def dispose(): Unit = {
    disposed = true
    credentials.password.set("")
  }
}
