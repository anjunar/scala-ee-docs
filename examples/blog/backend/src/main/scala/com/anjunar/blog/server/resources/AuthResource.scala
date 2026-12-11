package com.anjunar.blog.server.resources

import com.anjunar.blog.server.ApiProblems
import java.time.Instant

import com.anjunar.blog.model.*
import com.anjunar.blog.rest.AuthApi
import com.anjunar.blog.server.accounts.AccountRecovery
import com.anjunar.blog.server.platform.{Crypto, PasswordHash}
import com.anjunar.blog.server.security.{BlogPrincipal, Caller, Limiters}
import com.anjunar.scalaee.cdi.inject.Inject
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.cdi.CurrentSession
import com.anjunar.scalaee.rs.{BadRequestException, NotAuthorizedException, WebApplicationException}

import scala.concurrent.Future

/** Signing in and out, the session's state, and the account mails (chapters 15 to 17). */
class AuthResource @Inject() (
    current: CurrentSession,
    caller: Caller,
    limiters: Limiters,
    recovery: AccountRecovery
) extends AuthApi:

  override def session(): Future[SessionState] =
    given Session = current.get
    Future.successful(state(caller.csrfToken(), signedIn))

  override def me(): Future[Account] =
    given Session = current.get
    Future.successful(signedIn.getOrElse(throw new NotAuthorizedException("Session")))

  // #login
  override def login(body: LoginRequest): Future[SessionState] =
    given session: Session = current.get
    if caller.principal.nonEmpty then throw new WebApplicationException(409)
    val email = Account.canonicalEmail(Option(body).map(_.email).orNull)
    val password = Option(body).map(_.password).orNull
    if email.isEmpty || email.length > 254 || password == null || password.isEmpty || password.length > 128 then
      ApiProblems.answer(400, "Use an email address and a password")
    limiters.login.check(email, caller.remoteAddress)
    val found = session.query[Account].where(_.email === email).option
    val valid = limiters.login.withHashing(
      PasswordHash.verify(password, found.map(_.passwordHash.get).getOrElse(PasswordHash.decoy))
    )
    val account = found.filter(a => valid && !a.locked.get).getOrElse(throw new NotAuthorizedException("Session"))
    val principal = new BlogPrincipal(account.id.get, account.authenticationVersion.get, Instant.now(), account.role.get)
    val token     = Crypto.newToken()
    caller.establish(principal, token)
    Future.successful(state(token, Some(account), principal.role == AccountRole.ADMIN))
  // #login

  override def logout(): Future[SessionState] =
    val token = Crypto.newToken()
    caller.end(token)
    Future.successful(state(token, None))

  override def register(body: EmailRequest): Future[RecoveryResult] = issue(body, TokenPurpose.REGISTER)

  override def forgotPassword(body: EmailRequest): Future[RecoveryResult] = issue(body, TokenPurpose.RESET)

  override def confirm(body: TokenPasswordRequest): Future[RecoveryResult] = complete(body, TokenPurpose.REGISTER)

  override def resetPassword(body: TokenPasswordRequest): Future[RecoveryResult] = complete(body, TokenPurpose.RESET)

  private def issue(body: EmailRequest, purpose: TokenPurpose): Future[RecoveryResult] =
    given Session = current.get
    val email = Account.canonicalEmail(Option(body).map(_.email).orNull)
    if email.isEmpty || email.length > 254 || !email.matches("[^@\\s]+@[^@\\s]+") then
      ApiProblems.answer(400, "Use a valid email address")
    limiters.recovery.check(s"$purpose:$email", caller.remoteAddress)
    recovery.requestLink(email, purpose)
    Future.successful(RecoveryResult("accepted"))

  private def complete(body: TokenPasswordRequest, purpose: TokenPurpose): Future[RecoveryResult] =
    given Session = current.get
    if body == null || !AccountToken.wellFormed(body.token) || !Passwords.acceptable(body.password) then
      ApiProblems.answer(400, "Use a valid link and a password with 15 to 128 characters")
    limiters.recovery.check("consume:" + Crypto.sha256Hex(body.token), caller.remoteAddress)
    recovery.complete(body, purpose)
    Future.successful(RecoveryResult("completed"))

  private def signedIn(using session: Session): Option[Account] =
    caller.principal.flatMap(p => session.find[Account](p.accountId))

  // #state
  private def state(token: String, account: Option[Account], admin: Boolean = caller.admin): SessionState =
    val result = SessionState(token, account)
    result.links =
      if admin then
        Vector(
          Link("editorial", "/service/editorial/posts"),
          Link("uploadImage", "/service/editorial/media", "POST"),
          Link("authors", "/service/editorial/authors"),
          Link("tags", "/service/editorial/tags")
        )
      else Vector.empty
    result
  // #state
