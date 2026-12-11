package guides.servlet

import com.anjunar.scalaee.json.Json
import com.anjunar.scalaee.servlet.json.JsonHttp.* // request.json, response.writeJson

// #imports
import com.anjunar.scalaee.servlet.*
import com.anjunar.scalaee.servlet.annotation.WebServlet
import com.anjunar.scalaee.servlet.http.*
// #imports

// #hello
@WebServlet("/hello") // found by discovery
final class Hello extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    response.contentType = "text/plain"
    response.writer.write(s"Hello, ${request.getParameter("name").getOrElse("world")}!") // an Option, not null
// #hello

// #filter
/** Lets a request through only with a known token, and tells the servlets behind it who is calling. */
final class Bearer(tokens: Map[String, String]) extends HttpFilter:
  override protected def doFilter(request: HttpServletRequest, response: HttpServletResponse, chain: FilterChain): Unit =
    request.getHeader("Authorization").map(_.stripPrefix("Bearer ")).flatMap(tokens.get) match
      case Some(user) =>
        request.setAuthentication(Authentication(user, "Bearer", Set("reader")))
        chain.doFilter(request, response)
      case None => response.sendError(401)

final class Me extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    val name = request.userPrincipal.map(_.name).getOrElse("nobody")
    response.writer.write(s"$name, reader: ${request.isUserInRole("reader")}")
// #filter

// #async
/** Answers a second later. The request waits without holding a thread, on every host. */
final class Later extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    val async = request.startAsync()
    val _ = async.schedule(1000) {
      response.writer.write("done")
      async.complete()
    }
// #async

// #json
/** Reads a JSON body and answers with JSON; a body that is no JSON is the filter JsonProblems' 400. */
final class Echo extends HttpServlet:
  override protected def doPost(request: HttpServletRequest, response: HttpServletResponse): Unit =
    response.writeJson(Json.Obj("received" -> request.json))
// #json
