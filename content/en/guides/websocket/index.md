# WebSocket

Scala EE WebSocket serves annotated RFC 6455 endpoints directly from a Scala EE Servlet deployment — bringing Jakarta
WebSocket's familiar endpoint model to HotSpot, GraalVM native images, and Node.js with zero runtime reflection.

## What it is for

When a client needs server-initiated updates — live dashboards, chat rooms, collaborative indicators — a WebSocket
endpoint keeps a full-duplex connection open. Your endpoint class handles open, message, close, and error callbacks and
pushes frames back asynchronously through `Session`.

It replaces Jakarta WebSocket's annotated server endpoints (`undertow-websockets-jsr`), preserving `@ServerEndpoint`,
`@OnOpen`, `@OnMessage`, `@OnClose`, `@OnError`, `@PathParam`, and `ServerEndpointConfig.Configurator`. Endpoints
discover through Reflection's build-time registry and upgrade cleanly over Servlet's HTTP/1.1 upgrade seam.

## The build

```sbt src=guides/build.sbt#websocket
lazy val websocket = project
  .in(file("websocket"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // the endpoints, and the configurators they name (@reflect)
    libraryDependencies ++= Seq(
      ee("scala-ee-websocket"),                   // endpoints on Scala EE Servlet, with the API
      ee("scala-ee-security"),                    // the caller of the handshake
      munit
    )
  )
```

| Artifact | Platforms | What it adds |
|---|---|---|
| `scala-ee-websocket-api` | JVM, Scala.js | the annotations, `Session`, `CloseReason`, the handshake hook |
| `scala-ee-websocket` | JVM, Scala.js | the protocol and the deployment on Scala EE Servlet |

## An endpoint

```scala src=guides/websocket/src/main/scala/guides/websocket/Rooms.scala#imports
import com.anjunar.scalaee.websocket.*
```

```scala src=guides/websocket/src/main/scala/guides/websocket/Rooms.scala#endpoint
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
```

* Each connection gets an instance of its own, made through the public no-argument constructor, or as a CDI bean
  where Servlet's CDI integration is installed. State shared between connections lives elsewhere, `Rooms` below.
* The path is relative to the deployment's context. A segment is a literal or a whole-segment variable,
  `/rooms/{room}`, which `@PathParam` binds to a `String`.
* Each callback takes what it needs, in any order: the `Session`, `@PathParam` strings, and the one value of its kind,
  the message's `String` for `@OnMessage`, the `CloseReason` for `@OnClose`, the `Throwable` for `@OnError`.
* `session.sendText` returns a `Future[Unit]`. On the JVM the write is done when it returns; on Node.js the future
  completes later. A session is safe to use from any thread: messages from several threads go out whole, one after the
  other.
* `close(CloseReason(code, phrase))` starts the closing handshake; `@OnClose` follows however the connection ended.

```scala src=guides/websocket/src/main/scala/guides/websocket/Rooms.scala#rooms
/** The connections of each room, shared by every endpoint instance. */
object Rooms:
  private var rooms = Map.empty[String, Set[Session]]

  def join(room: String, session: Session): Unit = synchronized { rooms = rooms.updated(room, members(room) + session) }
  def leave(room: String, session: Session): Unit = synchronized { rooms = rooms.updated(room, members(room) - session) }
  def members(room: String): Set[Session]          = synchronized(rooms.getOrElse(room, Set.empty))

  def send(room: String, line: String): Unit = members(room).filter(_.isOpen).foreach(_.sendText(line))
```

## The handshake

The configurator sees each handshake before the connection opens: its headers, its HTTP session (never created by
it), its caller. What it puts into `config.userProperties` is the connection's `session.userProperties`:

```scala src=guides/websocket/src/main/scala/guides/websocket/Rooms.scala#configurator
/** Sees every handshake before the connection opens, and hands the endpoint what it needs. */
@reflect // described although only an annotation's argument names it
class Admission extends ServerEndpointConfig.Configurator:
  override def modifyHandshake(config: ServerEndpointConfig, request: HandshakeRequest, response: HandshakeResponse): Unit =
    request.userPrincipal.foreach(principal => config.userProperties.update("user", principal.name))
```

The handshake is a request of the deployment, so a mechanism of [Scala EE Security](../security/index.md) has named
its caller before the configurator runs. A configurator does not refuse a handshake: the endpoint above admits the
connection and closes it with 1008 and a reason the client can show.

## The deployment

```scala src=guides/websocket/src/main/scala/guides/websocket/Main.scala#server-imports
import com.anjunar.scalaee.http.HttpServer
import com.anjunar.scalaee.servlet.container.{DeploymentInfo, Servlets}
import com.anjunar.scalaee.websocket.container.WebSocketDeploymentInfo
```

```scala src=guides/websocket/src/main/scala/guides/websocket/Main.scala#deployment
def deployment(mechanism: HttpAuthenticationMechanism): DeploymentInfo =
  val info = Servlets.deployment.setContextPath("/")
  WebSocketDeploymentInfo()
    .addEndpoint(Reflection.of[RoomSocket])
    .setIdleTimeout(120_000)                       // a quiet connection says goodbye with 1001 after two minutes
    .install(info)                                 // a DeploymentException names every problem of the endpoints
  Security.install(info, mechanism)                // the handshake has the caller, as every request does
```

```scala src=guides/websocket/src/main/scala/guides/websocket/Main.scala#server
def server(port: Int, mechanism: HttpAuthenticationMechanism): HttpServer =
  val manager = Servlets.newContainer().addDeployment(deployment(mechanism))
  manager.deploy()
  HttpServer.builder.addHttpListener(port, "127.0.0.1").setHandler(manager.start()).build()
```

`install` reads every endpoint and throws one `DeploymentException` with all their problems, WS101 to WS107: a path
that is no template, a callback declared twice, a parameter that cannot be bound, a configurator Reflection does not
describe. `discover("package")` finds the endpoints of a package in place of `addEndpoint`.

| Limit | Default | Set with |
|---|---|---|
| A message's size | 64 KiB, beyond it 1009 | `setMaxMessageSize`, or `@OnMessage(maxMessageSize = …)` per endpoint |
| The close handshake | 5 s for the client's answer | `setCloseTimeout` |
| A quiet connection | none of its own; Servlet's `ServerOptions.UpgradeIdleTimeout` | `setIdleTimeout`, which says goodbye with 1001 |
| A client that takes nothing | Servlet's `ServerOptions.WriteTimeout`, 30 s | the server's options |

## Live models

> [!IMPORTANT]
> New in 1.2, which is not released yet. [What 1.2 brings](../../start/next.md) says how to try it.

A live model is an object of [properties](../property/index.md) that the server holds. A page has a copy of its own, whose
properties are set as the server's are, so whatever the page binds to them follows. The page writes no code for messages.

The contract is a trait for both sides:

```scala src=next/server/src/main/scala/next/Boards.scala#live-contract
final class Board:
  val title = Property("")
  val tasks = ListProperty[Task]()

@Live
trait Boards:
  def board: LiveModel[Board]

object Boards extends LiveContract[Boards]
```

On the server a `LiveSource` holds the model. `update` hands it out, from any thread, and sends what differs afterwards to
everybody who follows:

```scala src=next/server/src/main/scala/next/Boards.scala#live-source
val board = LiveSource(new Board, mapper)

def rename(title: String): Unit = board.update(_.title.set(title))   // everybody who follows the board sees it
```

The endpoint says what a connection may follow. A method that throws a `LiveRefusedException` tells the client why it may not:

```scala src=next/server/src/main/scala/next/Boards.scala#live-endpoint
@ServerEndpoint("/live")
class BoardsEndpoint extends LiveEndpoint(Boards, LiveBoards.mapper):
  def models(session: Connection): Boards = new Boards:                // who may follow what is decided here
    def board: LiveModel[Board] = LiveBoards.board
```

The client is the same in a browser, on Node.js and on the JVM:

```scala src=next/server/src/main/scala/next/Boards.scala#live-client
val live      = new LiveClient[Boards](address, LiveBoards.mapper)
val following = live.follow(_.board, board)                        // board.title follows the server's from now on
```

`_.board` is a call that the compiler checks, with its parameters where it has some: `_.board(id)`. `LiveSources` holds a source
for each such key while somebody follows it.

* **It goes one way.** A page that wants a change calls the [REST contract](../jax-rs/index.md), and the model that changes is
  the answer to everybody.
* **Only the difference is sent**, as JSON, once for each `update`. A slow client sees fewer steps, not a growing queue.
* **A lost connection** is made again by itself, and the client then gets the whole state. `following.state` says how it is.
* Everybody who follows a source sees the same. What only some may see is another source, with a view of its own.
* On a page that the server rendered, `follow` belongs [after the hydration](../ui/rendering.md#what-only-the-browser-knows).

| Artifact | What it adds |
|---|---|
| `scala-ee-websocket-live` | the contract and the client |
| `scala-ee-websocket-live-server` | the sources and the endpoint |

### A model from the database

A source that is fed takes its model from something that runs while somebody looks at it. A
[live query](../orm/index.md#live-queries) of the ORM is that:

```scala src=next/server/src/main/scala/next/Boards.scala#live-fed
def ofDatabase(database: Database): LiveSource[Board] =
  LiveSource.fed(new Board, mapper): board =>
    database.live:                                                   // runs while somebody looks at the board
      val tasks = Session.current.query[Task].orderBy(_.id.asc).list
      board.update(_.tasks.setAll(tasks))
```

The first follower starts the query, and the last one who leaves ends it. A REST resource that saves a task has no line about
the board, and still everybody sees it.

## Testing

A test talks to the endpoint over a real socket, with the JDK's own client:

```scala src=guides/websocket/src/test/scala/guides/websocket/WebSocketSuite.scala#client-imports
import java.net.http.{HttpClient, WebSocket}
```

```scala src=guides/websocket/src/test/scala/guides/websocket/WebSocketSuite.scala#client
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
```

```scala src=guides/websocket/src/test/scala/guides/websocket/WebSocketSuite.scala#chat
val ada = Client(s"ws://127.0.0.1:$port/rooms/kitchen", "X-User" -> "ada")
val bob = Client(s"ws://127.0.0.1:$port/rooms/kitchen", "X-User" -> "bob")
val deadline = System.nanoTime() + 5_000_000_000L       // the server may still be in @OnOpen when the client has its 101
while Rooms.members("kitchen").size < 2 && System.nanoTime() < deadline do Thread.sleep(10)

ada.socket.sendText("tea?", true).join()
assertEquals(bob.next(), "ada: tea?")
assertEquals(ada.next(), "ada: tea?")

val guest = Client(s"ws://127.0.0.1:$port/rooms/kitchen") // no caller
assertEquals(guest.next(), "1008 sign in first")
```

In the browser the client is the browser's own `WebSocket`, `org.scalajs.dom.WebSocket` from Scala.js.

## Recipes

### Send JSON

The API carries text. A message in JSON is written and read with the [JSON mapper](../json-mapper/index.md) on both
sides: `mapper.write(value).render` into the text sent, `mapper.read[T](Json.parse(text))` from the text received.

### Long work in a callback

On the JVM each connection's callbacks run on its own virtual thread, so a callback may block, on a database for
instance, and holds up only its own connection. On Node.js the callbacks run on the event loop, so long work there is
asynchronous.

## What differs from Jakarta EE

* **Server endpoints only, text only.** Apart from the client of [live models](#live-models), there is no client API (`@ClientEndpoint`, `ContainerProvider`), no binary
  messages, no encoders and decoders, no partial messages and no programmatic endpoints. A binary message from a client
  is answered with 1003.
* **No subprotocols and no extensions.** The 101 names none, so clients send plain frames.
* **`sendText` returns a `Future`** in place of `getBasicRemote` and `getAsyncRemote`.
* **Bounded by default.** A message is limited to 64 KiB unless set; Jakarta's default is unlimited.
* **No `checkOrigin` and no refusal from the configurator**: the endpoint closes the connection with a reason.

<!-- pages: written by docsSync -->

---

[← Security](../security/index.md) · [Contents](../../SUMMARY.md) · [Mail →](../mail/index.md)
