package com.anjunar.blog.server.accounts

import com.anjunar.blog.server.ApiProblems
import java.time.Instant

import scala.util.control.NonFatal

import com.anjunar.blog.model.*
import com.anjunar.blog.server.{MailConfig, ServerConfig}
import com.anjunar.blog.server.platform.{Background, Crypto, MailTransport, PasswordHash}
import com.anjunar.scalaee.cdi.context.ApplicationScoped
import com.anjunar.scalaee.cdi.inject.{Inject, Singleton}
import com.anjunar.scalaee.mail.{Body, Mail, Mailbox}
import com.anjunar.scalaee.mail.sasl.Credential
import com.anjunar.scalaee.mail.smtp.{Security, SmtpClient, SmtpSettings, Submission, Timeouts}
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.rs.{BadRequestException, ServiceUnavailableException}

/** The account mails (chapter 17), sent after the transaction that stored the token has committed, on a turn of their
  * own, so that the request does not wait for the relay. Failures are logged without the recipient or the text.
  */
@Singleton
class AccountMail @Inject() (config: ServerConfig):

  /** The relay, or 503 where none is configured: nothing is stored then. */
  def configuration(): MailConfig = config.mail.getOrElse(throw new ServiceUnavailableException("No mail relay is configured"))

  // #enqueue
  def enqueue(relay: MailConfig, email: String, purpose: TokenPurpose, token: String): Unit =
    Background.run { () =>
      try
        deliver(relay, email, purpose, token) match
          case Submission.Accepted(_, _, _) => ()
          case other => System.err.println(s"Account email delivery failed (${other.productPrefix}); request a new link.")
      catch
        case NonFatal(error) =>
          System.err.println(s"Account email delivery failed (${error.getClass.getSimpleName}); request a new link.")
  // #enqueue
    }

  private def deliver(relay: MailConfig, email: String, purpose: TokenPurpose, token: String): Submission =
    val registration = purpose == TokenPurpose.REGISTER
    val path         = if registration then "/en/confirm" else "/en/reset-password"
    val link         = s"${config.publicOrigin}$path#token=$token"
    val text =
      s"""Open this link to ${if registration then "confirm your email and choose a password" else "choose a new password"}:
         |
         |$link
         |
         |This link expires in 30 minutes and works once. Requesting another link replaces it.
         |If you did not request this email, you can ignore it.
         |""".stripMargin
    // #deliver
    val mail = Mail(
      from = Mailbox(relay.from),
      to = Seq(Mailbox(email)),
      subject = if registration then "Confirm your blog account" else "Reset your blog password",
      body = Body.text(text)
    ).prepared()
    val settings = SmtpSettings(
      relay.host,
      relay.port,
      if relay.startTls then Security.StartTls else Security.Plain,
      relay.username.zip(relay.password).map((user, password) => Credential.Password(user, password)),
      Timeouts.all(5000)
    )
    SmtpClient(settings, MailTransport.connector()).send(mail)
    // #deliver

/** Registration and password resets by mail (chapter 17): a link with a one-time token, its digest stored, valid for
  * 30 minutes; the address's other links of the same purpose end with it. The original serialised the requests of one
  * address with a PostgreSQL advisory lock; here the unique keys of tokens and accounts and a row lock on the token do
  * that, so that no SQL is written outside the ORM's query language.
  */
@Singleton
class AccountRecovery @Inject() (mail: AccountMail):

  def requestLink(rawEmail: String, purpose: TokenPurpose)(using session: Session): Unit =
    val relay   = mail.configuration()
    val email   = Account.canonicalEmail(rawEmail)
    val account = session.query[Account].where(_.email === email).option
    // #request-link
    val eligible = purpose match
      case TokenPurpose.REGISTER => account.isEmpty
      case TokenPurpose.RESET    => account.exists(!_.locked.get)
    if eligible then
      val now = Instant.now()
      // Expired entries are housekeeping only; validity is always checked when a link is used.
      session.deleteWhere[AccountToken](t => t.email === email && t.expiresAt <= now)
      session.deleteWhere[AccountToken](t => t.email === email && t.purpose === purpose)
      val raw   = Crypto.newToken()
      val token = new AccountToken
      token.digest.set(Crypto.sha256Hex(raw))
      token.email.set(email)
      token.purpose.set(purpose)
      token.expiresAt.set(now.plusSeconds(AccountToken.LifetimeSeconds))
      token.authenticationVersion.set(account.map(_.authenticationVersion.get).getOrElse(-1L))
      try session.save(token)
      catch case _: UniqueViolation => () // a concurrent request of the same address has sent its link
      session.afterCommit(mail.enqueue(relay, email, purpose, raw))
    // #request-link

  def complete(input: TokenPasswordRequest, purpose: TokenPurpose)(using session: Session): Unit =
    val digest = Crypto.sha256Hex(input.token)
    val token = session.query[AccountToken]
      .where(t => t.digest === digest && t.purpose === purpose)
      .forUpdate
      .option
      .getOrElse(invalid())
    if !Instant.now().isBefore(token.expiresAt.get) then invalid()
    val email = token.email.get
    val found = session.query[Account].where(_.email === email).option
    purpose match
      case TokenPurpose.REGISTER =>
        if found.nonEmpty then invalid()
        val account = new Account
        account.email.set(email)
        account.role.set(AccountRole.READER)
        account.passwordHash.set(PasswordHash.create(input.password))
        try session.save(account)
        catch case _: UniqueViolation => invalid()
      case TokenPurpose.RESET =>
        val account = found.flatMap(a => session.find[Account](a.id.get, LockWait.Wait)).getOrElse(invalid())
        if account.locked.get || account.authenticationVersion.get != token.authenticationVersion.get then invalid()
        account.passwordHash.set(PasswordHash.create(input.password))
        account.authenticationVersion.set(Math.addExact(account.authenticationVersion.get, 1L))
        session.save(account)
    session.deleteWhere[AccountToken](t => t.email === email && t.purpose === purpose)

  private def invalid(): Nothing = ApiProblems.answer(400, "The link is invalid or has expired")
