# 5. Accounts

Readers and editors authenticate with email and password. HTTP sessions store a revocable `BlogPrincipal`, Scala EE
Security populates the verified caller on every API request, and Scala EE Mail delivers one-time registration and
password-reset links after transaction commit.

## The caller

The caller is the application's own principal, with what every request needs to know of it:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/security/Security.scala#principal
final class BlogPrincipal(
    val accountId: UUID,
    val authenticationVersion: Long,
    val issuedAt: Instant,
    val role: AccountRole
) extends CallerPrincipal(accountId.toString):

  def active(account: Option[Account], now: Instant): Boolean = account.exists { value =>
    !value.locked.get && value.authenticationVersion.get == authenticationVersion &&
    !now.isBefore(issuedAt) && now.isBefore(issuedAt.plusSeconds(SessionKeys.AbsoluteSeconds))
  }
```

A principal stays valid while its account is not locked, for at most eight hours, and only as long as the account's
`authenticationVersion` is the one it was issued with. A new password raises the version, which ends every session of
the account at once.

## Signing in

Signing in is a REST call, `POST /service/auth/login`:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/resources/AuthResource.scala#login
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
```

* `limiters.login` allows five attempts per address and thirty per client address within a minute, and four password
  derivations at a time; beyond that the answer is 429 with `Retry-After`.
* `PasswordHash.verify` runs for an unknown address too, against a decoy hash, so the time of the answer does not
  tell whether an address has an account.
* A locked account and a wrong password get the same answer, 401.

The resource puts the principal into the session through the caller bean:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/security/Security.scala#establish
/** A new session id with the principal and a new token: the old id is worthless after signing in. */
def establish(principal: BlogPrincipal, token: String): Unit =
  val session = request.getSession()
  request.changeSessionId()
  session.setAttribute(SessionKeys.Principal, principal)
  session.setAttribute(SessionKeys.Csrf, token)
```

`changeSessionId()` gives the session a new id, so that an id someone fixed before the sign-in is worth nothing after
it. The CSRF token is new too (chapter 6).

## The mechanism

On every later request, the application's authentication mechanism restores the caller from the session:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/security/Security.scala#mechanism
/** Scala EE Security's mechanism: restores the account the session carries while it is still
  * valid, else forgets it. Signing in puts the principal into the session ([[com.anjunar.blog.server.resources.AuthResource]]).
  * It runs before the request's unit of work, so it reads the account in a read-only session of its own.
  */
@Singleton
class SessionMechanism @Inject() (database: Database) extends HttpAuthenticationMechanism:

  override def validateRequest(
      request: HttpServletRequest,
      response: HttpServletResponse,
      context: HttpMessageContext
  ): AuthenticationStatus =
    if !request.requestURI.startsWith("/service/") then context.doNothing()
    else
      request.getSession(false).flatMap(_.getAttribute(SessionKeys.Principal)) match
        case Some(principal: BlogPrincipal) =>
          val account = database.readOnlySession(Session.current.find[Account](principal.accountId))
          if principal.active(account, Instant.now()) then
            context.notifyContainerAboutLogin(principal, Set(principal.role.toString))
          else
            request.getSession(false).foreach(_.removeAttribute(SessionKeys.Principal))
            context.doNothing()
        case _ => context.doNothing()

  override def cleanSubject(request: HttpServletRequest, response: HttpServletResponse, context: HttpMessageContext): Unit =
    request.getSession(false).foreach(_.invalidate())
```

* It looks only at API requests, under `/service/`. It runs before the request's unit of work, so it reads the
  account in a read-only session of its own.
* `notifyContainerAboutLogin(principal, roles)` makes the principal the request's caller: `request.userPrincipal` in
  Servlet, `SecurityContext` in JAX-RS. Its role is its group.
* A principal that is no longer valid leaves the session, and the request goes on without a caller.
* `cleanSubject` ends the session on `request.logout()`.

Resources ask the caller bean, which reads the request's principal:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/security/Security.scala#caller
@RequestScoped
class Caller @Inject() (request: HttpServletRequest):

  def principal: Option[BlogPrincipal] = request.userPrincipal.collect { case p: BlogPrincipal => p }

  def admin: Boolean = principal.exists(_.role == AccountRole.ADMIN)

  /** 401 without a session, 403 for a reader. */
  def requireAdmin(): BlogPrincipal =
    val p = principal.getOrElse(throw new NotAuthorizedException("Session"))
    if p.role != AccountRole.ADMIN then throw new ForbiddenException()
    p
```

The [Security guide](../guides/security/index.md) explains mechanisms, stores and sessions in general.

## Registration and a new password by mail

Registering and resetting a password work alike: the server mails a link with a one-time token, and the link's page
sends the token back with the new password. The token's digest is stored, never the token:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/accounts/Accounts.scala#request-link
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
```

* `eligible`: an address can register when it has no account, and reset when it has one that is not locked. An
  address that cannot gets the same answer as one that can, `accepted`, so the call does not tell who has an account.
* `deleteWhere` removes the address's expired links and its earlier link for the same purpose, each in one statement.
* `session.afterCommit` sends the mail only once the token is stored. If the transaction fails, no mail goes out with
  a link that would not work.

The mail itself:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/accounts/Accounts.scala#deliver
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
```

`prepared()` fixes the date and the `Message-ID`; `Security.StartTls` requires TLS before the password goes to the
relay; `MailTransport.connector()` is the platform's connection (chapter 9). The mail goes out after the request, so
the person does not wait for the relay:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/accounts/Accounts.scala#enqueue
def enqueue(relay: MailConfig, email: String, purpose: TokenPurpose, token: String): Unit =
  Background.run { () =>
    try
      deliver(relay, email, purpose, token) match
        case Submission.Accepted(_, _, _) => ()
        case other => System.err.println(s"Account email delivery failed (${other.productPrefix}); request a new link.")
    catch
      case NonFatal(error) =>
        System.err.println(s"Account email delivery failed (${error.getClass.getSimpleName}); request a new link.")
```

A failure is logged without the address or the text, and the person asks for a new link. The
[Mail guide](../guides/mail/index.md) has the outcomes and what a worker that retries does with each. Where a mail must
not be lost, also when the process dies before it is sent, [Transaction](../guides/transaction/index.md) keeps it in the
database until the relay has it.

Next: [6. Who may do what](permissions.md).

<!-- pages: written by docsSync -->

---

[← 4. JSON](json.md) · [Contents](../SUMMARY.md) · [6. Who may do what →](permissions.md)
