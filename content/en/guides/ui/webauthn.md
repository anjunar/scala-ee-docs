# Passkeys

With a passkey, a visitor signs in with a fingerprint, a face or a PIN, and no password exists that could be stolen. The
browser's interface for it is WebAuthn, and `scala-ee-ui-browser-webauthn` makes it typed.

[▶ Live example](https://docs.anjunar.com/en/guides/ui/webauthn "component: ui/passkeys")

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Passkeys.scala#imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.statement.foreach
import com.anjunar.scalaee.ui.webauthn.WebAuthn

import scala.concurrent.ExecutionContext
```

</details>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Passkeys.scala#support
final class PasskeySupport extends ElementComponent:
  val tagName = "ul"

  private val lines = Property(Vector("Asking the browser …"))

  override def compose(): Unit =
    given ExecutionContext = environment.executionContext
    render(this) {
      foreach(lines, identity)(line => li { text(line) {} })
      Rendering.afterHydration {                          // only the browser can answer
        for
          device   <- WebAuthn.isUserVerifyingPlatformAuthenticatorAvailable()
          autofill <- WebAuthn.isConditionalMediationAvailable()
        do lines.set(Vector(
          s"Passkeys in this browser: ${answer(WebAuthn.isAvailable)}",
          s"This device can keep one, with its fingerprint or PIN: ${answer(device)}",
          s"Passkeys among the suggestions of a name field: ${answer(autofill)}"
        ))
      }
    }

  private def answer(value: Boolean): String = if value then "yes" else "no"
```

Passkeys work on pages with `https`, and on `localhost`. `WebAuthn.isAvailable` is `false` elsewhere, and on the server. Offer
them where it is `true`, and keep another way in.

## Two ceremonies

Both go the same way: the server makes options with a random challenge, the browser asks the visitor and signs the challenge,
and the server checks the signature.

```scala src=guides/ui-services/src/main/scala/guides/services/Passkeys.scala#api
/** The four requests. The server makes the options, and checks what the browser signed. */
@Path("/passkeys")
trait PasskeyApi:
  @POST @Path("/registration/options") @Produces("application/json")
  def registrationOptions(): Json

  @POST @Path("/registration") @Consumes("application/json")
  def register(credential: Json): Unit

  @POST @Path("/login/options") @Produces("application/json")
  def loginOptions(): Json

  @POST @Path("/login") @Consumes("application/json")
  def login(credential: Json): Unit
```

<details><summary>Imports</summary>

```scala src=guides/ui-services/src/main/scala/guides/services/Passkeys.scala#imports
import com.anjunar.scalaee.json.Json
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.rs.*
import com.anjunar.scalaee.rs.client.DeferredCalls
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.rest.Calls
import com.anjunar.scalaee.ui.webauthn.WebAuthn

import scala.concurrent.{ExecutionContext, Future}
import scala.scalajs.js
import scala.util.{Failure, Success}
```

</details>

```scala src=guides/ui-services/src/main/scala/guides/services/Passkeys.scala#buttons
final class Passkeys(service: DeferredCalls[PasskeyApi]) extends ElementComponent:
  val tagName = "div"

  private val status = Property("")

  override def compose(): Unit =
    render(this) {
      button("Sign in with a passkey") { onClick(_ => report(signIn(), "Welcome back.")) }
      button("Add a passkey") { onClick(_ => report(add(), "The passkey is kept.")) }
      paragraph { text(status) {} }
    }

  /** Of a visitor who is signed in. */
  private def add(): Future[Unit] =
    given ExecutionContext = environment.executionContext
    for
      options    <- service(_.registrationOptions())
      credential <- WebAuthn.registerJson(options.render)     // the browser asks the visitor
      _          <- service(_.register(Json.parse(credential.toJson)))
    yield ()

  private def signIn(): Future[Unit] =
    given ExecutionContext = environment.executionContext
    for
      options    <- service(_.loginOptions())
      credential <- WebAuthn.authenticateJson(options.render)
      _          <- service(_.login(Json.parse(credential.toJson)))
    yield ()

  private def report(work: => Future[Unit], done: String): Unit =
    Calls.callTry(_ => work) {
      case Success(_) => status.set(done)
      case Failure(js.JavaScriptException(e: js.Error)) if e.name == "NotAllowedError" =>
        status.set("Cancelled, or it took too long.")
      case Failure(error) => status.set(error.getMessage)
    }(using this)
```

| Call | Does |
|---|---|
| `WebAuthn.registerJson(options)` | makes a passkey for a visitor who is signed in |
| `WebAuthn.authenticateJson(options)` | signs in with one |

The options are the JSON of the WebAuthn standard, in which binary values are Base64 URL texts, and `credential.toJson` is the
standard's answer. Libraries for the server speak this form, so the page passes both through and looks at neither.

The browser shows its own window. When the visitor closes it, or does nothing for too long, the `Future` fails with the
browser's `NotAllowedError`. That is not a fault of the page: say so calmly and offer the button again. The browser also wants
to see a click before it opens the window, so start from a handler and not when the page opens.

## On the server

The server has the work that counts, and the UI brings nothing for it. Use a library for WebAuthn, and let it:

1. make a new challenge for every attempt, keep it in the session, and take it once;
2. check the challenge, the origin and the name of the site in what comes back, and the signature with the stored key;
3. keep the public key, the id and the counter of each passkey with the account.

When the signature is right, the visitor is signed in as with a password. [Security](../security/index.md) describes the session
that follows.

## Passkeys among the suggestions

A browser can offer passkeys where it offers stored names: in the suggestions of an input with
`autocomplete = "username webauthn"`. This call waits in the background until the visitor picks one, so it starts with the page
and needs no click:

| Part | Value |
|---|---|
| ask first | `WebAuthn.isConditionalMediationAvailable()` |
| the setting | `CredentialRequestSettings(mediation = Some(CredentialMediationRequirement.Conditional))` |
| the end | `CredentialRequestSettings.signal` takes an `AbortSignal`. Abort it before a click on the button starts another call, and when the component [goes](components.md) |

Only one call runs at a time in a page.

## Typed options

When the page makes the options itself, in a trial or from a service of its own form, `PublicKeyCredentialCreationOptions` and
`PublicKeyCredentialRequestOptions` have a parameter for each member. `register` and `authenticate` take them. The names that the
standard defines are constants, for instance in `UserVerificationRequirement`, `ResidentKeyRequirement` and
`AuthenticatorAttachment`. All of them are strings, so a value that came later than this library can be used.

`WebAuthn.clientCapabilities()` asks the browser what else it can do, and `WebAuthnClientCapability` names the answers.

## After a passkey was deleted

The visitor's device does not know that the server has forgotten a passkey, and goes on offering it. Where the browser can do it,
tell the device:

| Call | Says |
|---|---|
| `signalUnknownCredential` | this passkey is not valid here any more |
| `signalAllAcceptedCredentials` | these are the valid ones |
| `signalCurrentUserDetails` | this is the visitor's name now |

<!-- pages: written by docsSync -->

---

[← CDI in the tree](cdi.md) · [Contents](../../SUMMARY.md) · [JavaFX →](javafx.md)
