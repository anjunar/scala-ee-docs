# Security

Scala EE Security authenticates HTTP requests entering a Servlet deployment: plug in one application-defined mechanism,
back it with identity stores, and surface the verified caller and groups uniformly across `HttpServletRequest` and
JAX-RS `SecurityContext`.

## What it is for

Every incoming request runs through your authentication mechanism before any application filter or servlet executes.
The mechanism validates credentials against whichever identity store you choose, optionally binds the caller into the
HTTP session (with automatic session-ID rotation on login), and exposes the caller to `request.userPrincipal`,
`isUserInRole`, and JAX-RS `SecurityContext`. Calling `request.logout()` tears down both principal and session cleanly.

It replaces Jakarta Security (Soteria) across HotSpot, GraalVM native images, and Node.js while preserving its core
types: `HttpAuthenticationMechanism`, `HttpMessageContext`, `IdentityStore`, `CredentialValidationResult`,
`CallerPrincipal`, and `AuthenticationStatus`.

## The build

```sbt src=guides/build.sbt#security
lazy val security = project
  .in(file("security"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      ee("scala-ee-security"),                 // the runtime on Servlet, with the API
      ee("scala-ee-jax-rs-servlet"),           // JAX-RS on Servlet: its SecurityContext shows the caller
      ee("scala-ee-servlet-testkit") % Test,   // the deployment in memory
      munit
    )
  )
```

| Artifact | What it adds |
|---|---|
| `scala-ee-security-api` | the API an application's mechanism and stores are written against |
| `scala-ee-security` | the runtime on Scala EE Servlet: `Security.install`, the filter, the registered session, logout |
| `scala-ee-security-cdi` | the mechanism and its stores as CDI beans, installed by Servlet's automatic start |

## The caller

```scala src=guides/security/src/main/scala/guides/security/Accounts.scala#imports
import com.anjunar.scalaee.security.CallerPrincipal
import com.anjunar.scalaee.security.credential.{Credential, UsernamePasswordCredential}
import com.anjunar.scalaee.security.identitystore.{CredentialValidationResult, IdentityStore}
```

```scala src=guides/security/src/main/scala/guides/security/Accounts.scala#principal
/** The caller, with what the application needs of it on every request. */
final class Member(name: String, val id: Long) extends CallerPrincipal(name)
```

`CallerPrincipal` is open, so the application's caller carries what it needs on every request, its id here. It is
Servlet's `UserPrincipal` and JAX-RS's at once: both hand out the object the mechanism gave, subclass and all.

## Identity stores

A store checks a credential and answers with the caller and its groups:

```scala src=guides/security/src/main/scala/guides/security/Accounts.scala#store
/** An account as it is stored: never the password, only its hash and the salt it was hashed with. */
final case class Account(id: Long, name: String, salt: Array[Byte], hash: Array[Byte], groups: Set[String])

final class Accounts(find: String => Option[Account]) extends IdentityStore:
  def validate(credential: Credential): CredentialValidationResult = credential match
    case c: UsernamePasswordCredential =>
      find(c.caller) match
        case Some(account) if MessageDigest.isEqual(Hashes.of(c.password.value, account.salt), account.hash) =>
          CredentialValidationResult(Member(account.name, account.id), account.groups) // the caller and its groups
        case _ => CredentialValidationResult.Invalid                                   // a wrong name or password
    case _ => CredentialValidationResult.NotValidated                                  // a kind this store does not check
```

```scala src=guides/security/src/test/scala/guides/security/SecuritySuite.scala#store-use
store.validate(UsernamePasswordCredential("ada", "lovelace")) match
  case CredentialValidationResult.Valid(member: Member, groups) => assertEquals((member.id, groups), (1L, Set("member", "admin")))
  case other                                                    => fail(s"not valid: $other")
assertEquals(store.validate(UsernamePasswordCredential("ada", "wrong")), CredentialValidationResult.Invalid)
assertEquals(store.validate(Token("t")), CredentialValidationResult.NotValidated)
```

* `Valid(principal, groups)` for a right credential, `Invalid` for a wrong one, `NotValidated` for a kind of credential
  the store does not check. The groups are the caller's roles, one to one.
* `UsernamePasswordCredential` holds the password as characters, and `clear()` overwrites them. A credential of the
  application's own kind is a subclass of `Credential`.
* The runtime calls no store itself. The mechanism decides which store it asks and when, so a store is any object the
  mechanism can reach: a constructor parameter, or a CDI bean.

The store keeps a hash of each password, never the password, and compares in constant time:

```scala src=guides/security/src/main/scala/guides/security/Accounts.scala#hashes
object Hashes:
  private val random = SecureRandom()

  def salt(): Array[Byte] =
    val bytes = new Array[Byte](16)
    random.nextBytes(bytes)
    bytes

  def of(password: Array[Char], salt: Array[Byte]): Array[Byte] =
    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(password, salt, 210_000, 256)).getEncoded
```

## The mechanism

```scala src=guides/security/src/main/scala/guides/security/Mechanisms.scala#mechanism-imports
import com.anjunar.scalaee.security.AuthenticationStatus
import com.anjunar.scalaee.security.authentication.mechanism.http.{HttpAuthenticationMechanism, HttpMessageContext}
import com.anjunar.scalaee.security.credential.{Credential, UsernamePasswordCredential}
import com.anjunar.scalaee.security.identitystore.{CredentialValidationResult, IdentityStore}
import com.anjunar.scalaee.servlet.http.{HttpServletRequest, HttpServletResponse}
```

```scala src=guides/security/src/main/scala/guides/security/Mechanisms.scala#mechanism
/** Signs in with a form posted to /login, and keeps the caller in the HTTP session. */
final class FormLogin(store: IdentityStore) extends HttpAuthenticationMechanism:
  def validateRequest(request: HttpServletRequest, response: HttpServletResponse, context: HttpMessageContext): AuthenticationStatus =
    if request.method == "POST" && request.requestURI == "/login" then
      val credential = UsernamePasswordCredential(request.getParameter("name").getOrElse(""), request.getParameter("password").getOrElse(""))
      val result     = try store.validate(credential) finally credential.clear() // wipes the password's characters
      result match
        case CredentialValidationResult.Valid(principal, groups) => context.setRegisterSession(principal.name, groups)
        case _                                                   => ()
      context.notifyContainerAboutLogin(result) // Success, or SendFailure: 401, and /login is not reached
    else context.doNothing()                    // the request goes on, as the session's caller if it has one
```

`validateRequest` runs for every request and tells the runtime what to do through its status:

| Status | How the mechanism gets it | What the request does |
|---|---|---|
| `Success` | `context.notifyContainerAboutLogin(...)` | goes on, as the caller the mechanism named |
| `NotDone` | `context.doNothing()` | goes on as it came: as the session's caller, or without one |
| `SendFailure` | an invalid result passed to `notifyContainerAboutLogin`, or `context.responseUnauthorized()` | ends, with 401 unless the mechanism answered itself |
| `SendContinue` | the mechanism answered, a redirect or a challenge | ends with that answer |

`secureResponse` runs after the application has served the request, and `cleanSubject` when it logs the caller out.
Both have defaults.

## The deployment

```scala src=guides/security/src/main/scala/guides/security/App.scala#app-imports
import com.anjunar.scalaee.security.servlet.Security
import com.anjunar.scalaee.servlet.container.{DeploymentInfo, Servlets}
import com.anjunar.scalaee.servlet.http.{HttpServlet, HttpServletRequest, HttpServletResponse}
```

```scala src=guides/security/src/main/scala/guides/security/App.scala#resource
@Path("me")
class Me:
  @GET @Produces("text/plain")
  def get(@Context security: SecurityContext): String =
    security.userPrincipal match
      case Some(member: Member) => s"${member.name} #${member.id}, admin: ${security.isUserInRole("admin")}"
      case _                    => "nobody"
```

```scala src=guides/security/src/main/scala/guides/security/App.scala#servlets
/** Reached after a successful sign-in only: the mechanism answered a failed one with 401. */
final class SignedIn extends HttpServlet:
  override protected def doPost(request: HttpServletRequest, response: HttpServletResponse): Unit =
    response.writer.write(s"signed in as ${request.userPrincipal.map(_.name).getOrElse("-")}")

final class Logout extends HttpServlet:
  override protected def doPost(request: HttpServletRequest, response: HttpServletResponse): Unit =
    request.logout()                     // the mechanism's cleanSubject, then the caller leaves request and session
    request.getSession(false).foreach(_.invalidate())
    response.status = 204
```

```scala src=guides/security/src/main/scala/guides/security/App.scala#deployment
def deployment(store: Accounts): DeploymentInfo =
  val rest = RestApplication.builder.path("api").resources(Reflection.of[Me]).build()
  val info = Servlets.deployment
    .addServlet(Servlets.servlet("login", new SignedIn).addMapping("/login"))
    .addServlet(Servlets.servlet("logout", new Logout).addMapping("/logout"))
    .addServlet(RestServlet.info(rest))
  Security.install(info, new FormLogin(store)) // its filter first, before every filter the deployment has
```

`Security.install` adds the runtime's filter to every path and puts it first, so that every filter of the application
sees the caller. A deployment has one mechanism; installing twice fails. JAX-RS needs nothing of its own: its servlet
builds the `SecurityContext` from the request, whose principal is the mechanism's `Member`, with `isUserInRole` from
its groups and `SCALA_EE_SECURITY` as the authentication scheme.

## Sessions and logout

```scala src=guides/security/src/test/scala/guides/security/SecuritySuite.scala#test-imports
import com.anjunar.scalaee.servlet.testkit.ServletTestKit
```

```scala src=guides/security/src/test/scala/guides/security/SecuritySuite.scala#session
val server = ServletTestKit.deploy(App.deployment(store))
val client = server.client()                                        // keeps the session's cookie
val form   = "application/x-www-form-urlencoded"

assertEquals(client.get("/api/me").text, "nobody")
assertEquals(client.post("/login", "name=ada&password=wrong", form).status, 401)
assertEquals(client.post("/login", "name=ada&password=lovelace", form).text, "signed in as ada")
assertEquals(client.get("/api/me").text, "ada #1, admin: true")      // the session's caller, without a form

assertEquals(client.post("/logout", "", form).status, 204)
assertEquals(client.get("/api/me").text, "nobody")
```

* `context.setRegisterSession(name, groups)` together with a login keeps the caller in the HTTP session. The session's
  later requests have the caller before the mechanism runs, so a mechanism with nothing to do returns `doNothing()`.
  It is still asked on every request, and may refuse a session whose account was locked meanwhile.
* A login registered in a session that existed before gets a new session id first, so an id an attacker fixed before
  the login carries nothing.
* `request.logout()` calls the mechanism's `cleanSubject`, then removes the caller from the request and the
  registration from the session, whatever `cleanSubject` did.

## With CDI

With `scala-ee-security-cdi` the mechanism is a bean of type `HttpAuthenticationMechanism`, of any scope, and its stores
are beans it takes through its constructor: `@ApplicationScoped final class FormLogin(store: IdentityStore)`. Servlet's
automatic start then installs the filter; a server built by hand calls `SecurityCdi(container).install(info)` beside
Servlet's and JAX-RS's CDI integrations. CDI's injected `HttpServletRequest` is the request the runtime hands on, so
its `logout()` reaches the mechanism. Two mechanism beans are the deployment problem SE101, which `cdiValidate` and the
container's start report.

## Recipes

### A token per request

A client without a session sends a token with every request. The mechanism turns the header into a credential of the
application's own kind, and the store that knows tokens checks it:

```scala src=guides/security/src/main/scala/guides/security/Mechanisms.scala#token
/** A credential of the application's own. */
final class Token(val value: String) extends Credential

/** A caller per request, from a bearer token, for clients without a session. */
final class TokenLogin(tokens: IdentityStore) extends HttpAuthenticationMechanism:
  def validateRequest(request: HttpServletRequest, response: HttpServletResponse, context: HttpMessageContext): AuthenticationStatus =
    request.getHeader("Authorization").filter(_.startsWith("Bearer ")) match
      case Some(header) => context.notifyContainerAboutLogin(tokens.validate(Token(header.drop(7))))
      case None         => context.doNothing()
```

Nothing is registered, so each request carries its own caller.

### Only for administrators

A route policy stays the application's JAX-RS filter, which asks the `SecurityContext`: the
[JAX-RS guide's](../jax-rs/index.md#filters-and-name-binding) `AdminPolicy` binds such a filter to the methods
annotated `@AdminOnly`. With this member the `SecurityContext` it asks is the mechanism's caller.

### The caller of a WebSocket

A WebSocket handshake is a request of the deployment. Served through the filter chain, it has the caller like every
other request: [WebSocket](../websocket/index.md) reads it from the handshake's `userPrincipal`.

## What differs from Jakarta EE

* **Only what an application writes itself.** There are no built-in mechanisms (Basic, Form, OpenID Connect), no
  database or LDAP stores, no store handler, no remember-me, no `@RolesAllowed` and no security constraints in
  `web.xml`. A mechanism is a class of a few lines, as above; a route policy is a JAX-RS filter.
* **One mechanism per deployment**, asked for every request, also when the session has a caller.
* **No JASPIC.** The runtime is a servlet filter, first in the deployment, on the JVM and on Node.js alike.
* **Scala types**: `Option` where Jakarta returns `null`, `Set[String]` for groups, enums for the statuses and results.
* **No `SecurityContext` of its own**: Servlet's request and JAX-RS's `SecurityContext` answer the same questions.

<!-- pages: written by docsSync -->

---

[← ORM](../orm/index.md) · [Contents](../../SUMMARY.md) · [WebSocket →](../websocket/index.md)
