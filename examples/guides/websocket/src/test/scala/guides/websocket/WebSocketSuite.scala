package guides.websocket

import java.net.URI
import java.util.concurrent.{CompletionStage, LinkedBlockingQueue, TimeUnit}

import scala.concurrent.Await
import scala.concurrent.duration.*

import com.anjunar.scalaee.security.AuthenticationStatus
import com.anjunar.scalaee.security.authentication.mechanism.http.{HttpAuthenticationMechanism, HttpMessageContext}
import com.anjunar.scalaee.servlet.http.{HttpServletRequest, HttpServletResponse}

// #client-imports
import java.net.http.{HttpClient, WebSocket}
// #client-imports

/** A caller named by a header: enough for a test, never for an application. */
final class HeaderLogin extends HttpAuthenticationMechanism:
  def validateRequest(request: HttpServletRequest, response: HttpServletResponse, context: HttpMessageContext): AuthenticationStatus =
    request.getHeader("X-User").fold(context.doNothing())(name => context.notifyContainerAboutLogin(name, Set.empty))

// #client
/** A client from the JDK: what arrives goes into a queue, and the close as "code reason". */
final class Client(url: String, headers: (String, String)*):
  val messages = LinkedBlockingQueue[String]()
  private val listener = new WebSocket.Listener:
    override def onText(socket: WebSocket, data: CharSequence, last: Boolean): CompletionStage[?] =
      messages.add(data.toString)
      socket.request(1)
      null
    override def onClose(socket: WebSocket, code: Int, reason: String): CompletionStage[?] =
      messages.add(s"$code $reason")
      null
  private val builder = HttpClient.newHttpClient().newWebSocketBuilder()
  headers.foreach((name, value) => builder.header(name, value))
  val socket: WebSocket = builder.buildAsync(URI.create(url), listener).join()

  def next(): String = messages.poll(5, TimeUnit.SECONDS)
// #client

class WebSocketSuite extends munit.FunSuite:

  test("a chat room over a real socket"):
    val running = Main.server(0, new HeaderLogin)
    val port    = Await.result(running.start(), 10.seconds).head.address.port
    try
      // #chat
      val ada = Client(s"ws://127.0.0.1:$port/rooms/kitchen", "X-User" -> "ada")
      val bob = Client(s"ws://127.0.0.1:$port/rooms/kitchen", "X-User" -> "bob")
      val deadline = System.nanoTime() + 5_000_000_000L       // the server may still be in @OnOpen when the client has its 101
      while Rooms.members("kitchen").size < 2 && System.nanoTime() < deadline do Thread.sleep(10)

      ada.socket.sendText("tea?", true).join()
      assertEquals(bob.next(), "ada: tea?")
      assertEquals(ada.next(), "ada: tea?")

      val guest = Client(s"ws://127.0.0.1:$port/rooms/kitchen") // no caller
      assertEquals(guest.next(), "1008 sign in first")
      // #chat
    finally Await.result(running.stop(), 10.seconds)
