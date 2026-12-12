package guides.services

// #imports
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
// #imports

// #api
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
// #api

// #buttons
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
// #buttons
