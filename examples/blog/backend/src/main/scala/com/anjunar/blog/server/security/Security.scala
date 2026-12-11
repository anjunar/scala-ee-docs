package com.anjunar.blog.server.security

import java.nio.charset.StandardCharsets.UTF_8
import java.time.Instant
import java.util.UUID

import com.anjunar.blog.model.{Account, AccountRole}
import com.anjunar.blog.server.ServerConfig
import com.anjunar.blog.server.platform.Crypto
import com.anjunar.scalaee.annotation.Priority
import com.anjunar.scalaee.cdi.context.{ApplicationScoped, RequestScoped}
import com.anjunar.scalaee.cdi.inject.{Inject, Produces, Singleton}
import com.anjunar.scalaee.http.session.CookieSessionConfig
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.rs.{ForbiddenException, NotAuthorizedException, WebApplicationException}
import com.anjunar.scalaee.rs.container.{ContainerRequestContext, ContainerRequestFilter, ContainerResponseContext, ContainerResponseFilter}
import com.anjunar.scalaee.rs.core.Response
import com.anjunar.scalaee.rs.ext.Provider
import com.anjunar.scalaee.security.{AuthenticationStatus, CallerPrincipal}
import com.anjunar.scalaee.security.authentication.mechanism.http.{HttpAuthenticationMechanism, HttpMessageContext}
import com.anjunar.scalaee.servlet.cdi.DeploymentCustomizer
import com.anjunar.scalaee.servlet.http.{HttpServletRequest, HttpServletResponse}

/** The signed-in account in the HTTP session (the original's `SessionPrincipal`): valid while the account is not
  * locked, its authentication version is unchanged (a password reset ends every session) and for at most eight hours.
  */
// #principal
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
// #principal

object SessionKeys:
  val Principal       = "blog.principal"
  val Csrf            = "blog.csrf"
  val CookieName      = "BLOGSESSION"
  val IdleMinutes     = 15
  val AbsoluteSeconds = 8L * 60 * 60

// #mechanism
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
// #mechanism

/** Who calls: the principal the mechanism restored, and the request's CSRF token. */
// #caller
@RequestScoped
class Caller @Inject() (request: HttpServletRequest):

  def principal: Option[BlogPrincipal] = request.userPrincipal.collect { case p: BlogPrincipal => p }

  def admin: Boolean = principal.exists(_.role == AccountRole.ADMIN)

  /** 401 without a session, 403 for a reader. */
  def requireAdmin(): BlogPrincipal =
    val p = principal.getOrElse(throw new NotAuthorizedException("Session"))
    if p.role != AccountRole.ADMIN then throw new ForbiddenException()
    p
// #caller

  def requireAccount(): BlogPrincipal = principal.getOrElse(throw new NotAuthorizedException("Session"))

  def remoteAddress: String = request.remoteAddr

  /** The session's CSRF token, created with the session where there is none. */
  def csrfToken(): String =
    val session = request.getSession()
    session.getAttribute(SessionKeys.Csrf).map(_.toString).getOrElse {
      val token = Crypto.newToken()
      session.setAttribute(SessionKeys.Csrf, token)
      token
    }

  // #establish
  /** A new session id with the principal and a new token: the old id is worthless after signing in. */
  def establish(principal: BlogPrincipal, token: String): Unit =
    val session = request.getSession()
    request.changeSessionId()
    session.setAttribute(SessionKeys.Principal, principal)
    session.setAttribute(SessionKeys.Csrf, token)
  // #establish

  /** Ends the session and starts an anonymous one with a new token. */
  def end(token: String): Unit =
    request.getSession(false).foreach(_.invalidate())
    request.getSession().setAttribute(SessionKeys.Csrf, token)

  /** 403 unless a changing request carries the session's token and does not come from another site. */
  // #check-csrf
  def checkCsrf(): Unit =
    val supplied = request.getHeader("X-CSRF-Token").getOrElse("")
    val expected = request.getSession(false).flatMap(_.getAttribute(SessionKeys.Csrf)).map(_.toString)
    val crossSite = request.getHeader("Sec-Fetch-Site").contains("cross-site")
    if crossSite || supplied.length > 128 ||
      !expected.exists(token => Crypto.constantTimeEquals(token.getBytes(UTF_8), supplied.getBytes(UTF_8)))
    then throw new WebApplicationException(Response.status(403).build())
  // #check-csrf

/** The session cookie as the original set it: `BLOGSESSION`, HttpOnly, SameSite=Lax, Secure unless configured off, and
  * 15 minutes without a request end a session.
  */
@Singleton
class SessionSettings:
  @Produces
  def sessions(config: ServerConfig): DeploymentCustomizer = info =>
    info
      .setSessionConfig(CookieSessionConfig(cookieName = SessionKeys.CookieName, secure = Some(config.secureCookies)))
      .setDefaultSessionTimeout(SessionKeys.IdleMinutes)
    ()

// #csrf
/** Every changing request needs the session's CSRF token; every answer of the API is not to be cached. */
@Provider
@Priority(2200)
class CsrfFilter @Inject() (caller: Caller) extends ContainerRequestFilter, ContainerResponseFilter:

  override def filter(request: ContainerRequestContext): Unit =
    if !Set("GET", "HEAD", "OPTIONS").contains(request.method) then caller.checkCsrf()
// #csrf

  override def filter(request: ContainerRequestContext, response: ContainerResponseContext): Unit =
    response.headers.putSingle("Cache-Control", "no-store")
    response.headers.putSingle("Pragma", "no-cache")
    response.headers.putSingle("X-Content-Type-Options", "nosniff")

/** A fixed window of a minute per key (the original's `LoginLimiter`): five sign-ins per address, thirty per client
  * address, at most 4096 windows, and at most four password derivations at once; 429 beyond. Its state is under its
  * lock: on the JVM requests run in parallel (on Node.js the lock costs nothing).
  */
class Limiter:
  private final case class Window(start: Long, count: Int)
  private val windows = scala.collection.mutable.Map.empty[String, Window]
  private var hashing = 0

  def check(key: String, address: String, now: Long = Instant.now().getEpochSecond): Unit =
    val admitted = synchronized {
      windows.filterInPlace((_, window) => now - window.start < 60)
      val keys = Seq(("email:" + key, 5), ("address:" + address, 30))
      val refused = keys.exists((k, limit) => windows.get(k).exists(_.count >= limit)) ||
        windows.size + keys.count((k, _) => !windows.contains(k)) > 4096
      if !refused then
        keys.foreach { (k, _) =>
          val old = windows.getOrElse(k, Window(now, 0))
          windows.update(k, old.copy(count = old.count + 1))
        }
      !refused
    }
    if !admitted then reject()

  def withHashing[A](work: => A): A =
    val admitted = synchronized { if hashing >= 4 then false else { hashing += 1; true } }
    if !admitted then reject()
    try work
    finally synchronized { hashing -= 1 }

  private def reject(): Nothing =
    throw new WebApplicationException(Response.status(429).header("Retry-After", "60").build())

/** Sign-in and account mails have separate budgets, so that mail requests never use up the sign-ins. */
@Singleton
class Limiters:
  val login    = new Limiter
  val recovery = new Limiter
