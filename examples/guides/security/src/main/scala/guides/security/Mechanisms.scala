package guides.security

// #mechanism-imports
import com.anjunar.scalaee.security.AuthenticationStatus
import com.anjunar.scalaee.security.authentication.mechanism.http.{HttpAuthenticationMechanism, HttpMessageContext}
import com.anjunar.scalaee.security.credential.{Credential, UsernamePasswordCredential}
import com.anjunar.scalaee.security.identitystore.{CredentialValidationResult, IdentityStore}
import com.anjunar.scalaee.servlet.http.{HttpServletRequest, HttpServletResponse}
// #mechanism-imports

// #mechanism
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
// #mechanism

// #token
/** A credential of the application's own. */
final class Token(val value: String) extends Credential

/** A caller per request, from a bearer token, for clients without a session. */
final class TokenLogin(tokens: IdentityStore) extends HttpAuthenticationMechanism:
  def validateRequest(request: HttpServletRequest, response: HttpServletResponse, context: HttpMessageContext): AuthenticationStatus =
    request.getHeader("Authorization").filter(_.startsWith("Bearer ")) match
      case Some(header) => context.notifyContainerAboutLogin(tokens.validate(Token(header.drop(7))))
      case None         => context.doNothing()
// #token
