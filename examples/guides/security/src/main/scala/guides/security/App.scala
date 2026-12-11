package guides.security

import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.rs.*
import com.anjunar.scalaee.rs.core.{Context, SecurityContext}
import com.anjunar.scalaee.rs.runtime.RestApplication
import com.anjunar.scalaee.rs.servlet.RestServlet

// #app-imports
import com.anjunar.scalaee.security.servlet.Security
import com.anjunar.scalaee.servlet.container.{DeploymentInfo, Servlets}
import com.anjunar.scalaee.servlet.http.{HttpServlet, HttpServletRequest, HttpServletResponse}
// #app-imports

// #resource
@Path("me")
class Me:
  @GET @Produces("text/plain")
  def get(@Context security: SecurityContext): String =
    security.userPrincipal match
      case Some(member: Member) => s"${member.name} #${member.id}, admin: ${security.isUserInRole("admin")}"
      case _                    => "nobody"
// #resource

// #servlets
/** Reached after a successful sign-in only: the mechanism answered a failed one with 401. */
final class SignedIn extends HttpServlet:
  override protected def doPost(request: HttpServletRequest, response: HttpServletResponse): Unit =
    response.writer.write(s"signed in as ${request.userPrincipal.map(_.name).getOrElse("-")}")

final class Logout extends HttpServlet:
  override protected def doPost(request: HttpServletRequest, response: HttpServletResponse): Unit =
    request.logout()                     // the mechanism's cleanSubject, then the caller leaves request and session
    request.getSession(false).foreach(_.invalidate())
    response.status = 204
// #servlets

object App:
  // #deployment
  def deployment(store: Accounts): DeploymentInfo =
    val rest = RestApplication.builder.path("api").resources(Reflection.of[Me]).build()
    val info = Servlets.deployment
      .addServlet(Servlets.servlet("login", new SignedIn).addMapping("/login"))
      .addServlet(Servlets.servlet("logout", new Logout).addMapping("/logout"))
      .addServlet(RestServlet.info(rest))
    Security.install(info, new FormLogin(store)) // its filter first, before every filter the deployment has
  // #deployment
