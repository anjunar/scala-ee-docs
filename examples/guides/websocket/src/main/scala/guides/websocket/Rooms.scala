package guides.websocket

import com.anjunar.scalaee.reflection.annotation.reflect

// #imports
import com.anjunar.scalaee.websocket.*
// #imports

// #endpoint
@ServerEndpoint(value = "/rooms/{room}", configurator = classOf[Admission])
class RoomSocket:                                     // one instance per connection
  @OnOpen
  def open(session: Session, @PathParam("room") room: String): Unit =
    if session.userProperties.contains("user") then Rooms.join(room, session)
    else session.close(CloseReason(CloseCodes.ViolatedPolicy, "sign in first"))

  @OnMessage(maxMessageSize = 4096L)                  // a longer message closes the connection with 1009
  def message(text: String, session: Session, @PathParam("room") room: String): Unit =
    Rooms.send(room, s"${session.userProperties("user")}: $text")

  @OnClose
  def closed(session: Session, @PathParam("room") room: String): Unit =
    Rooms.leave(room, session)

  @OnError
  def failed(error: Throwable): Unit = ()             // @OnClose follows
// #endpoint

// #configurator
/** Sees every handshake before the connection opens, and hands the endpoint what it needs. */
@reflect // described although only an annotation's argument names it
class Admission extends ServerEndpointConfig.Configurator:
  override def modifyHandshake(config: ServerEndpointConfig, request: HandshakeRequest, response: HandshakeResponse): Unit =
    request.userPrincipal.foreach(principal => config.userProperties.update("user", principal.name))
// #configurator

// #rooms
/** The connections of each room, shared by every endpoint instance. */
object Rooms:
  private var rooms = Map.empty[String, Set[Session]]

  def join(room: String, session: Session): Unit = synchronized { rooms = rooms.updated(room, members(room) + session) }
  def leave(room: String, session: Session): Unit = synchronized { rooms = rooms.updated(room, members(room) - session) }
  def members(room: String): Set[Session]          = synchronized(rooms.getOrElse(room, Set.empty))

  def send(room: String, line: String): Unit = members(room).filter(_.isOpen).foreach(_.sendText(line))
// #rooms
