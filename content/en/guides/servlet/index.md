# Servlet

Scala EE Servlet is an Undertow-inspired HTTP server (`scala-ee-http`) paired with a Jakarta Servlet 6.1 container in
idiomatic Scala 3 (`scala-ee-servlet`) — running the exact same handlers and servlets on HotSpot, GraalVM native images,
and Node.js.

## What it is for

Every HTTP exchange in Scala EE enters through this layer: JAX-RS runs as a servlet, WebSocket connections upgrade from
it, and SSR pages render directly through handlers or servlets. Lightweight services that need only a handful of routes
can embed `scala-ee-http`'s handler chain directly with zero servlet overhead.

It fills the role of Undertow in WildFly and Quarkus, deliberately preserving Undertow's handler shape so existing
Undertow deployments migrate with minimal friction.

| Host | Engine | A servlet's body |
|---|---|---|
| HotSpot, native image | the project's own, on the JDK's sockets, a virtual thread per request | read as it arrives |
| Node.js | `node:http` | buffered before the servlet runs |

An asynchronous servlet works the same on every host. A servlet that reads its body as a stream can mark itself
`@Streaming`; deploying it where the body is buffered fails, with the code W106, instead of blocking.

## The build

```sbt src=guides/build.sbt#servlet
lazy val servlet = project
  .in(file("servlet"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // what carries @WebServlet and the like, for discovery
    libraryDependencies ++= Seq(
      ee("scala-ee-servlet"),                // the container, and scala-ee-http: server, handlers, engines
      ee("scala-ee-servlet-json"),           // JSON bodies and problem documents
      ee("scala-ee-servlet-cdi"),            // under Scala EE CDI: servlets as beans, the server started at Startup
      ee("scala-ee-servlet-testkit") % Test, // deployments on the in-memory engine
      munit
    )
  )
```

| Artifact | What it adds |
|---|---|
| `scala-ee-http` | the server, its handlers and engines, TLS, sessions, the in-memory engine for tests |
| `scala-ee-servlet-api` | the Servlet API: `HttpServlet`, `HttpFilter`, requests, responses, sessions, `AsyncContext` |
| `scala-ee-servlet` | the container: deployments, mapping, filters, listeners, error pages, multipart |
| `scala-ee-servlet-json` | `request.json`, `response.writeJson`, problem documents (RFC 9457) |
| `scala-ee-servlet-cdi` | servlets, filters and listeners as CDI beans, request and session contexts, the server started at `Startup` |
| `scala-ee-servlet-testkit` | a deployment on the in-memory engine: requests and responses as values |

## A servlet

The Servlet API in Scala types: an `Option` where Jakarta returns `null`, a property where it has a getter and a
setter (`response.status = 404`, `response.contentType = "text/plain"`), a `Seq` for an enumeration.

```scala src=guides/servlet/src/main/scala/guides/servlet/Web.scala#imports
import com.anjunar.scalaee.servlet.*
import com.anjunar.scalaee.servlet.annotation.WebServlet
import com.anjunar.scalaee.servlet.http.*
```

```scala src=guides/servlet/src/main/scala/guides/servlet/Web.scala#hello
@WebServlet("/hello") // found by discovery
final class Hello extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    response.contentType = "text/plain"
    response.writer.write(s"Hello, ${request.getParameter("name").getOrElse("world")}!") // an Option, not null
```

A deployment is built in code, as with Undertow's `Servlets`, or found by discovery, or both. Discovery reads
Reflection's descriptions: `@WebServlet`, `@WebFilter` and `@WebListener` carry `@reflect`, so with
`reflectionScope := ReflectionScope.Annotated` the classes that carry them are described, in a native image too. A
servlet registered as an instance needs no description.

```scala src=guides/servlet/src/main/scala/guides/servlet/Main.scala#server-imports
import com.anjunar.scalaee.http.*
import com.anjunar.scalaee.http.handlers.PathHandler
import com.anjunar.scalaee.servlet.container.Servlets
```

```scala src=guides/servlet/src/main/scala/guides/servlet/Main.scala#deployment
def deployment(tokens: Map[String, String]) = Servlets.deployment
  .setContextPath("/app")
  .discover("guides.servlet") // @WebServlet, @WebFilter and @WebListener in this package
  .addServlet(Servlets.servlet("me", new Me).addMapping("/me"))
  .addServlet(Servlets.servlet("later", new Later).addMapping("/later").setAsyncSupported(true))
  .addServlet(Servlets.servlet("echo", new Echo).addMapping("/echo"))
  .addFilter(Servlets.filter("bearer", new Bearer(tokens)))
  .addFilterUrlMapping("bearer", "/me")
  .addFilter(Servlets.filter("problems", new JsonProblems))
  .addFilterUrlMapping("problems", "/echo")
```

Error pages, welcome files, static resources (`setResourceManager`), forms and multipart with their limits are as in
the specification. `deploy()` reports every problem of a deployment at once, with codes W101 to W113.

## The server

A server has listeners, options and one root handler. The deployment is a handler of the core, beside the
application's own:

```scala src=guides/servlet/src/main/scala/guides/servlet/Main.scala#server
def builder(port: Int): HttpServer.Builder =
  val manager = Servlets.newContainer().addDeployment(deployment(Map("t0k3n" -> "ann")))
  manager.deploy() // a DeploymentException names every problem at once
  val root = PathHandler()
    .addExactPath("/health", exchange => exchange.responseSender.send("ok")) // a handler of the core
    .addPrefixPath("/app", manager.start())                                   // the deployment as a handler
  HttpServer.builder
    .addHttpListener(port, "127.0.0.1")
    .setOption(ServerOptions.RequestTimeout, 60000)
    .setHandler(root)

def server(port: Int): HttpServer = builder(port).build()
```

```scala src=guides/servlet/src/main/scala/guides/servlet/Main.scala#main
def main(args: Array[String]): Unit =
  val running   = server(8080)
  val listeners = Await.result(running.start(), 10.seconds) // binding is asynchronous on Node.js
  println(s"listening on ${listeners.map(_.address).mkString(", ")}")
```

`start()` returns a `Future` of the bound listeners, `stop()` a `Future` that completes when running exchanges have
answered or `ShutdownTimeout` has passed. HTTPS is a listener:
`addHttpsListener(8443, host, TlsConfiguration.pem(chain, key))`, the same certificate on every host.

The core's handlers are `PathHandler`, `RoutingHandler`, `ResourceHandler`, `ResponseCodeHandler`, `RedirectHandler`,
`SessionHandler`, `EncodingHandler` (gzip), `ProxyPeerAddressHandler`, `GracefulShutdownHandler` and
`AccessLogHandler`. An exchange ends when its handler returns, unless the handler dispatched it; work that comes back
later goes through `exchange.execute(...)`, so that one exchange never runs on two threads at once.

The options and their defaults:

| Option | Default | |
|---|---|---|
| `MaxEntitySize` | 10 MiB | a larger request body is answered with 413 |
| `MaxRequestLine`, `MaxHeaderSize`, `MaxHeaders` | 8 KiB, 16 KiB, 100 | the parser's limits |
| `IdleTimeout`, `HeadTimeout`, `BodyTimeout` | 60 s, 20 s, 30 s | |
| `RequestTimeout` | 300 s | an exchange nobody ends is answered with 503 |
| `WriteTimeout` | 30 s | a response the client does not take fails, and the connection closes |
| `ShutdownTimeout` | 30 s | how long `stop()` waits for running exchanges |
| `MaxConnections` | no limit | per listener |
| `AllowEncodedSlash` | false | `%2F` in a path is refused with 400 unless set |

## Asynchronous requests

`startAsync` returns an `AsyncContext`: `complete`, `dispatch`, `start(body)` for a later turn, `completeWith(future)`,
and `schedule(delay)(body)` on the exchange's clock. A request that waits holds no thread on any host.

```scala src=guides/servlet/src/main/scala/guides/servlet/Web.scala#async
/** Answers a second later. The request waits without holding a thread, on every host. */
final class Later extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    val async = request.startAsync()
    val _ = async.schedule(1000) {
      response.writer.write("done")
      async.complete()
    }
```

A client that goes away while a request waits is an `onError` with a `ClientAbortException`. Read and write listeners
work on every host. A protocol of its own on top of HTTP/1.1 takes the connection after the response:
`ProtocolUpgrade.upgrade(request, protocol)(connection => ...)`, as [WebSocket](../websocket/index.md) does.

## Sessions and who is calling

`request.getSession(true)` creates a session; the cookie is `HttpOnly` and `SameSite=Lax`. The container implements no
authentication of its own: a filter or a handler in front of the deployment sets an `Authentication`, and
`userPrincipal`, `remoteUser`, `authType` and `isUserInRole` read it.

```scala src=guides/servlet/src/main/scala/guides/servlet/Web.scala#filter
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
```

[Security](../security/index.md) puts this in one place: a mechanism the application writes, asked before every request, and
the identity stores it asks.

## JSON

`scala-ee-servlet-json` reads and writes `scala-ee-json` values. The filter `JsonProblems` answers a body that is no
JSON with 400 and a problem document.

```scala src=guides/servlet/src/main/scala/guides/servlet/Web.scala#json
/** Reads a JSON body and answers with JSON; a body that is no JSON is the filter JsonProblems' 400. */
final class Echo extends HttpServlet:
  override protected def doPost(request: HttpServletRequest, response: HttpServletResponse): Unit =
    response.writeJson(Json.Obj("received" -> request.json))
```

In a handler of the core the same is `exchange.receiveJson()` and `exchange.sendJson(json)`.

## Testing

`ServletTestKit.deploy` deploys into the in-memory engine: requests and responses are values, there is no socket, and
the result is the same on every host.

```scala src=guides/servlet/src/test/scala/guides/servlet/ServletSuite.scala#testkit-imports
import com.anjunar.scalaee.servlet.testkit.ServletTestKit
```

```scala src=guides/servlet/src/test/scala/guides/servlet/ServletSuite.scala#testkit
val server   = ServletTestKit.deploy(Servlets.deployment.discover("guides.servlet"))
val response = server.get("/hello?name=Ada") // no socket: the in-memory engine
(response.status, response.text)             // (200, "Hello, Ada!")
```

```scala src=guides/servlet/src/test/scala/guides/servlet/ServletSuite.scala#filter-use
server.get("/me").status                                   // 401
server.get("/me", "Authorization" -> "Bearer t0k3n").text // "ann, reader: true"
```

The test kit's clock is manual: `advance(millis)` runs timeouts and scheduled turns.

```scala src=guides/servlet/src/test/scala/guides/servlet/ServletSuite.scala#async-use
val response = server.get("/later")
response.complete // false: the request waits
server.advance(1000)
response.text     // "done"
```

`blocking = true` makes the body a stream, as on the JVM; `disconnect(response)` lets the client go away.

## Under CDI

With `scala-ee-servlet-cdi` in an application of [Scala EE CDI](../cdi/index.md), the extension discovers the
deployment, creates servlets, filters and listeners as beans, binds the request context to every turn of a request and
the session context to its session, and offers `HttpServletRequest`, `HttpSession` and `ServletContext` as beans. A
deployment problem is a CDI deployment problem, so `cdiValidate` fails on it at build time. At `Startup` it starts the
server on port 8080, unless a bean says otherwise:

```scala src=guides/servlet/src/main/scala/guides/servlet/ServerSetup.scala#cdi
import com.anjunar.scalaee.servlet.cdi.{HttpServerCustomizer, ServerStartup}

/** Under Scala EE CDI: the server the extension starts at Startup, and a change to its builder. */
@Singleton object ServerSetup:
  @Produces def startup: ServerStartup = ServerStartup(port = 9000, packages = Seq("guides.servlet"))

  @Produces def timeouts: HttpServerCustomizer = _.setOption(ServerOptions.RequestTimeout, 30000)
```

`DeploymentCustomizer` beans change the deployment, `HttpServerCustomizer` beans the server; both run by their
`priority`, smaller first. `ServerStartup.Disabled` turns the start off, for tests or a server the application builds
itself.

## Recipes

### Put a handler in front of every request

A handler that wraps the root sees every request first, before routing; this is the place for a guard or for
headers every answer carries. On the builder it is `wrapHandler(next => new Guard(next))`; under CDI an
`HttpServerCustomizer` does the same. `addInitialHandlerChainWrapper` puts one in front of the deployment only.

### Write an access log

```scala src=guides/servlet/src/main/scala/guides/servlet/Main.scala#access-log
/** A line per request, in Apache's combined format, to the application's own logging. */
def logged(builder: HttpServer.Builder, log: String => Unit): HttpServer.Builder =
  builder.wrapHandler(next =>
    new AccessLogHandler(next, line => log(line), user = _.getAttachment(Authentication.Key).map(_.principal.name))
  )
```

The format is Apache's `combined` by default; `common` or a pattern of Undertow's tokens (`%h %u %t "%r" %s %b %D`)
choose another. `%t` is in UTC, and `%u` comes from the function `user`, since the core knows no user.

### Send files compressed

> [!IMPORTANT]
> New in 1.2, which is not released yet. [What 1.2 brings](../../start/next.md) says how to try it.

A build can compress the browser's files once, and better than a server could for each request. `precompressed` sends what
it left beside each file, `main.js.br` (Brotli) or `main.js.gz`, to a client that accepts it:

```scala src=next/server/src/main/scala/next/Files.scala#precompressed
Servlets.deployment.setResourceManager(ResourceManager.directory(bundle).precompressed)
```

`ResourceHandler` takes such a `ResourceManager` too. Each form has an `ETag` of its own, and the answer says
`Vary: Accept-Encoding`. [`sbt client/bundle`](../../reference/build.md#dev) writes such files. A compressed file that is
more than two seconds older than its file is taken for an earlier version's and not sent, so copy both with their times. Do
not call it for a directory that users write to: whoever stores `report.txt.gz` there decides what is sent for `report.txt`.

### Run behind a reverse proxy

`ProxyPeerAddressHandler` takes the client's address from `Forwarded` or `X-Forwarded-*`, but only from the peers its
predicate trusts, and of a list the last element, the one the proxy appended. A proxy in front is recommended on the
internet, for what the server does not do: rate limits per client and a minimum body rate.

## What differs from Jakarta EE

- **Virtual threads instead of XNIO I/O loops.** HotSpot and native images dedicate a virtual thread per connection;
  Node.js delegates to `node:http`. Handlers never need manual dispatch off an I/O thread just to perform blocking I/O.
- **Immutable values and loud failures.** Missing headers return `Option`, cookies are immutable values, and setting a
  header after response commit throws immediately rather than silently dropping it.
- **Strict RFC 9112 parsing.** Ambiguous or malformed wire framing is rejected and the connection closed immediately;
  paths decode and normalize strictly per Servlet 6.1 before reaching user code.
- **Bounded request lifetimes.** An uncompleted exchange terminates with HTTP 503 after `RequestTimeout` instead of
  leaking forever.
- **Intentionally omitted:** HTTP/2, AJP, session replication, `web.xml`, declarative security constraints, and
  container-managed `login`/`authenticate`. Deployments assemble cleanly in code or through build-time discovery.

<!-- pages: written by docsSync -->

---

[← JSON Mapper](../json-mapper/index.md) · [Contents](../../SUMMARY.md) · [JAX-RS →](../jax-rs/index.md)
