# JAX-RS

Scala EE JAX-RS brings Jakarta REST to Scala 3: annotated resources, providers, filters, exception mappers, and a typed
HTTP client that runs across JVM, native images, Node.js, and the browser. Define a service once as a Scala trait — the
server implements it and the client invokes it with full compile-time verification.

## What it is for

JAX-RS exposes and consumes REST APIs across the entire stack. On the server it mounts onto [Servlet](../servlet/index.md)
across HotSpot, GraalVM native images, and Node.js; on the client it calls over JDK `HttpClient` or browser `fetch`.
Payloads bind through [JSON Mapper](../json-mapper/index.md) with per-endpoint views, automatic path-parameter entity
loading, optimistic version checks, and RFC 9457 error responses.

It takes the place of Jakarta REST (RESTEasy / Jersey), keeping familiar annotations, provider traits, `Response`, and
client builders. Because descriptors come from build-time Reflection rather than classpath scanning, the complete
resource model is validated in one pass at deploy time — broken deployments fail before accepting a single request.

| | HotSpot | Native image | Node.js | Browser |
|---|---|---|---|---|
| The server | yes | yes, without metadata | yes | no |
| The client | yes, the JDK's HTTP client | yes | yes, `fetch` | yes, `fetch` |

On Node.js nothing may block: a method that waits returns a `Future`, and a provider that waits uses its `Async…`
form. Code written that way runs unchanged on the JVM.

## The build

```sbt src=guides/project/plugins.sbt#reflection-plugin
addSbtPlugin("com.anjunar" % "sbt-scala-ee-reflection" % "1.1.0")
```

```sbt src=guides/build.sbt#jax-rs
lazy val jaxRs = project
  .in(file("jax-rs"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // @Path, @Provider and what their signatures reach
    libraryDependencies ++= Seq(
      ee("scala-ee-jax-rs"),                  // the server's runtime, with the API
      ee("scala-ee-jax-rs-json-mapper"),      // objects as JSON through the mapper, on the server and the client
      ee("scala-ee-jax-rs-validation"),       // @Valid on parameters, violations as problem documents
      ee("scala-ee-jax-rs-servlet"),          // to serve it on Scala EE Servlet
      ee("scala-ee-json-mapper-validation"),  // the mapper validates what it reads
      ee("scala-ee-jax-rs-testkit") % Test,   // the application in memory, and a client that calls it
      munit
    )
  )
```

`ReflectionScope.Annotated` describes every class that carries an annotation of the API, `@Path`, `@Provider` and
the others, and what their signatures reach.

| Artifact | What it adds |
|---|---|
| `scala-ee-jax-rs-api` | the annotations, `Response`, the provider traits, the filters and contexts of server and client |
| `scala-ee-jax-rs` | the server's runtime: the resource model and its checks, matching, the pipeline, the in-memory floor |
| `scala-ee-jax-rs-client` | `ClientBuilder`, targets, invocations, proxies and calls over traits |
| `scala-ee-jax-rs-json` | the JSON tree of scala-ee-json as an entity, problem documents |
| `scala-ee-jax-rs-json-mapper` | objects as JSON through the mapper: views, entities by identity, prepared changes |
| `scala-ee-jax-rs-validation` | `@Valid` on parameters, violations answered as problem documents |
| `scala-ee-jax-rs-time` | `java.time` values as parameters, on the server and in a client |
| `scala-ee-jax-rs-servlet` | the application behind a servlet: `SeBootstrap` and `RestServlet` |
| `scala-ee-jax-rs-cdi`, `-client-cdi` | resources and providers as CDI beans; client traits as beans |
| `scala-ee-jax-rs-testkit` | the application in memory, and a client that calls it in the same process |

A program that only calls services needs `scala-ee-jax-rs-client`, with `-json` or `-json-mapper` for JSON.

## One contract for server and client

The examples of this guide keep notes. A note is a model class of [Property](../property/index.md) values, and its
views are objects of their own, because an annotation must be able to name them:

```scala src=guides/jax-rs/src/main/scala/guides/rest/Contract.scala#imports
import com.anjunar.scalaee.rs.*
import com.anjunar.scalaee.rs.core.MediaType
import com.anjunar.scalaee.rs.json.mapper.{UseView, ViewOf}
```

```scala src=guides/jax-rs/src/main/scala/guides/rest/Contract.scala#model
final class Note:
  @JsonId val id                      = Property("") // assigned by the server
  @NotBlank @Size(max = 80) val title = Property("")
  val text                            = Property("")
  val tags                            = ListProperty[String]()
  val version                         = Property(0)

/** Views live in objects of their own: an annotation names them. */
object Full extends ViewOf[Note]:
  val view = View[Note](_.id, _.title, _.text, _.tags, _.version)

object Summary extends ViewOf[Note]:
  val view = View[Note](_.id, _.title)

object NewNote extends ViewOf[Note]:
  val view = View[Note](_.title, _.text, _.tags)
```

The service is a trait. The server's resource class implements it, and a client calls the same trait:

```scala src=guides/jax-rs/src/main/scala/guides/rest/Contract.scala#contract
/** The REST contract: the server's resource class implements it, a client calls it. */
@Path("/notes") @Produces(MediaType.APPLICATION_JSON)
trait NotesApi:
  @GET @UseView(Summary)
  def list(@QueryParam("tag") tag: Option[String], @Valid @BeanParam paging: Paging): Seq[Note]

  @GET @Path("/{id}") @UseView(Full)
  def read(@PathParam("id") note: Note): Note // the server loads it; a client sends its identity

  @GET @Path("/titled/{title}") @UseView(Full)
  def titled(@PathParam("title") title: String): Note

  @POST @Consumes(MediaType.APPLICATION_JSON) @UseView(Full)
  def create(@UseView(NewNote) note: Note): Note // a body without a path parameter of its type: read new

  @PUT @Path("/{id}") @Consumes(MediaType.APPLICATION_JSON) @UseView(Full)
  def save(@PathParam("id") note: Note, body: Note): Future[Note] // the stored note, the document applied

  @DELETE @Path("/{id}") @AdminOnly
  def delete(@PathParam("id") note: Note): Unit // 204
```

What is written differently from Java:

* **Annotations take their values as repeated arguments**, `@Produces("text/plain", "application/json")`. Since 1.1
  `MediaType`'s names are constants, so an annotation may name them.
* **A parameter's name defaults to its own**, `@PathParam id: String`; give it where it differs, as above.
* **Absent is `Option`**, a repeated parameter is a `Seq`, `List`, `Vector` or `Set`. Any other parameter is required,
  and a request without it is answered with 400, naming it. `@DefaultValue("20")` is converted like a value that was
  sent.
* **Results** are a value, `Response`, `Unit` (204), `Option` (`None` is 204), a `Future` of any of these,
  `StreamingOutput`, or an `AsyncResponse` given through `@Suspended`.
* **An entity as a path parameter.** `read(@PathParam("id") note: Note)` takes a note: the server loads it by the id
  in the path, and a client sends the note's identity. A note that does not exist is 404.

## The resource

The resource class implements the contract and carries no annotation of its own. Its `@Path`, its media types and
its methods' annotations come from the trait:

```scala src=guides/jax-rs/src/main/scala/guides/rest/Server.scala#resource
/** The server's side: implements the contract and carries no annotation of its own. */
class Notes extends NotesApi:
  def list(tag: Option[String], paging: Paging): Seq[Note] =
    NoteStore.all.filter(n => tag.forall(n.tags.snapshot.contains)).slice((paging.page - 1) * paging.size, paging.page * paging.size)

  def read(note: Note): Note = note

  def titled(title: String): Note = NoteStore.all.find(_.title.get == title).getOrElse(throw new NoteMissing(title))

  def create(note: Note): Note = NoteStore.add(note)

  def save(note: Note, body: Note): Future[Note] = // one object here: the loader keeps one per identity
    body.version.set(body.version.get + 1)
    Future.successful(body)

  def delete(note: Note): Unit = NoteStore.remove(note.id.get)
```

An `EntityLoader` loads what a path or query parameter names by its identity:

```scala src=guides/jax-rs/src/main/scala/guides/rest/Server.scala#loader
/** Loads an entity a path or query parameter names by its identity; none is 404. */
final class NoteLoader extends EntityLoader:
  private val noteClass                        = summon[TypeToken[Note]].tpe.classSymbol
  def handles(tpe: Type): Boolean              = tpe.classSymbol == noteClass
  def load(tpe: Type, id: String): Option[Any] = NoteStore.get(id)
  def id(entity: Any): String                  = entity.asInstanceOf[Note].id.get
```

A class may also carry the annotations itself, without a trait, as in Jakarta REST. A class whose own path differs
from its trait's fails the deployment.

## The application

The mapper reads and writes the JSON. Here it validates what it reads against the model's constraints, and it knows
the note's version, so a save written against an older version is refused:

```scala src=guides/jax-rs/src/main/scala/guides/rest/Server.scala#mapper
private val builder = JsonMapper.builder.access(AccessControl.permitAll).version[Note](_.version) // a stale save is 409
val mapper: JsonMapper = builder.validation(ValidatorFactory.builder.forMapper(builder).build()).build()
```

The application names its path, its resources and providers, and the features that bring JSON and validation:

```scala src=guides/jax-rs/src/main/scala/guides/rest/Server.scala#application
def builder(mapper: JsonMapper): RestApplicationBuilder =
  RestApplication.builder
    .path("api")
    .resources(Reflection.of[Notes])
    .providers(Reflection.of[NoteMissingMapper], Reflection.of[HeaderAuthentication], Reflection.of[AdminPolicy])
    .register(JsonMapperFeature(mapper).loader(new NoteLoader))          // objects as JSON, entities by identity
    .register(ValidationFeature(ValidatorFactory.default.validator))     // @Valid on bean parameters
```

`.discover()` instead of `.resources(…)` and `.providers(…)` takes every `@Path` and `@Provider` class that Reflection
describes. `build()` checks everything that can be checked before the first request and throws one
`DeploymentException` with every problem: a template that does not parse, a parameter no conversion can make, two
entity parameters, two methods that match the same requests alike. `.deploy()` returns the problems instead of
throwing, and `application.report` lists each route with its parameters, filters and interceptors in their order.

## Parameters

Path, query, matrix, header, cookie and form parameters convert to the numbers, `Boolean`, `Char`, `BigInt`,
`BigDecimal` and `UUID`; to a described class with a `String` constructor or a companion `valueOf`, `fromString` or
`parse`; to a Scala `enum` by its cases' names; or through a `ParamConverterProvider` of yours, which comes first. A
value that does not convert is 404 for path, query and matrix parameters and 400 for the others.

A bean parameter is bound through its class's primary constructor. With `@Valid` before it, it is validated before
the method runs, and its violations are answered with 400:

```scala src=guides/jax-rs/src/main/scala/guides/rest/Contract.scala#paging
/** A bean parameter: bound through its constructor, validated with @Valid. */
final class Paging(
    @QueryParam("page") @DefaultValue("1") @Min(1) val page: Int,
    @QueryParam("size") @DefaultValue("20") @Max(50) val size: Int
)
```

`java.time` values arrive with `scala-ee-jax-rs-time`: register `JavaTimeParameters` on the server and in a client,
and they travel as ISO-8601.

## JSON and views

`JsonMapperFeature(mapper)` reads and writes objects through the [JSON mapper](../json-mapper/index.md), on the server
and in a client. `@UseView` names the view: on a method it is the view of the result and of the body, on a parameter
that parameter's own. So `create` reads a new note through `NewNote`, which leaves out the id and the version the
server sets, and answers with `Full`; `list` answers with `Summary`, only the id and the title.

A save takes the whole object. `save(@PathParam("id") note: Note, body: Note)` receives the stored note that the
path names, with the document applied to it, under strict rules:

* a member the view does not take is 400;
* another object's identity is 400;
* a version other than the stored one is 409, here from the mapper's declared version.

The loader keeps one object per identity, so `note` and `body` are the same object. A body without a path parameter
of its type, as in `create`, is read new.

```scala src=guides/jax-rs/src/test/scala/guides/rest/RestSuite.scala#save
val copy = done(api(_.read(created)))     // the client works on its own copy
copy.title.set("First, edited")
val saved = done(api(_.save(copy, copy))) // PUT /api/notes/1 with the whole note
assertEquals((saved.title.get, saved.version.get), ("First, edited", 2))

val stale = intercept[WebApplicationException](done(api(_.save(copy, copy)))) // copy still says version 1
assertEquals(stale.response.status, 409)
```

The answer is a new object with the version the server raised; a client that saves again saves the answer. Two rules
for the client:

* Save an object with the view it was read with, or a narrower one. A wider view sends what the client never
  received, its defaults, and the server would take them as changes. The client refuses such a call before anything
  is sent, with a `ProcessingException` that names both views.
* A client's mapper declares no version. A declared version is never read from a document, so the client would keep
  its own and every save would be stale.

A type that the mapper cannot write or read is found when it is used, in 1.1 with a 500. From
[1.2](../../start/next.md) on, which is not released yet, the deployment fails for it and names the method, the member and
its type. With the module `scala-ee-jax-rs-json-mapper-cdi` beside `scala-ee-jax-rs-cdi`, `cdiValidate` finds it in the
build.

## Errors

An exception a method throws goes to the nearest `ExceptionMapper` by the exception's class. A problem document of
RFC 9457 (`application/problem+json`) is the usual answer:

```scala src=guides/jax-rs/src/main/scala/guides/rest/Server.scala#exception-mapper
final class NoteMissing(val title: String) extends RuntimeException(s"no note titled $title")

@Provider
final class NoteMissingMapper extends ExceptionMapper[NoteMissing]:
  def toResponse(e: NoteMissing): Response =
    new ProblemDetails(404, "/problems/note-missing", "No such note", Some(s"no note is titled '${e.title}'")).response
```

The JSON modules answer their own errors that way: a document that does not parse, a mapper problem, a version
conflict and a violation of validation. The document's member `errors` holds each problem at its place, and a client
reads them back by member:

```scala src=guides/jax-rs/src/test/scala/guides/rest/RestSuite.scala#problems
val refused  = intercept[WebApplicationException](done(notes()(_.create(note("")))))
val problems = MappedProblems.of(refused)
assertEquals(refused.response.status, 400)
assertEquals(problems.all.map(p => p.pathText -> p.code), Vector("/title" -> "constraint"))
```

A `WebApplicationException` without a mapper is answered with its own response. In a client, a status the call did
not expect becomes Jakarta's exception for it, `NotFoundException` and the others, with the response buffered so its
problem document can be read.

## Filters and name binding

Filters, interceptors, readers, writers and exception mappers are Jakarta's traits, registered or found as
`@Provider` and ordered by `@Priority`. Request filters run by ascending priority, response filters by descending.

Authentication is not this layer's: `SecurityContext` shows what a filter in front established. The filter below
reads a header, which suits a test; a real application takes the caller from [Scala EE Security](../security/index.md).

```scala src=guides/jax-rs/src/main/scala/guides/rest/Server.scala#authentication
/** Who is calling, from a header; a real application takes it from Scala EE Security. */
@Provider @com.anjunar.scalaee.annotation.Priority(Priorities.AUTHENTICATION)
final class HeaderAuthentication extends ContainerRequestFilter:
  def filter(request: ContainerRequestContext): Unit =
    request.getHeaderString("X-User").foreach { value =>
      val roles = value.dropWhile(_ != ';').drop(1).split(',').toSet
      request.securityContext = new SecurityContext:
        def userPrincipal: Option[UserPrincipal] = Some(new UserPrincipal { def name: String = value.takeWhile(_ != ';') })
        def isUserInRole(role: String): Boolean  = roles(role)
        def isSecure: Boolean                    = false
        def authenticationScheme: Option[String] = Some("header")
    }
```

A policy annotation of the application's own, and a `DynamicFeature` that puts a filter in front of exactly the
methods that carry it:

```scala src=guides/jax-rs/src/main/scala/guides/rest/Contract.scala#admin
/** A policy annotation of the application's own: see the filter that enforces it. */
@reflect final class AdminOnly extends scala.annotation.StaticAnnotation
```

```scala src=guides/jax-rs/src/main/scala/guides/rest/Server.scala#policy
/** Puts a filter in front of every method that carries @AdminOnly, and of no other. */
@Provider
final class AdminPolicy extends DynamicFeature:
  def configure(resourceInfo: ResourceInfo, context: FeatureContext): Unit =
    if resourceInfo.resource.annotations.exists(_.instance.exists(_.isInstanceOf[AdminOnly])) then
      val _ = context.register(AdminFilter)

object AdminFilter extends ContainerRequestFilter:
  def filter(request: ContainerRequestContext): Unit =
    if !request.securityContext.isUserInRole("admin") then
      request.abortWith(new ProblemDetails(403, "/problems/forbidden", "Forbidden", Some("this needs an administrator")).response)
```

`@NameBinding` works as in Jakarta REST. A request filter runs before the body arrives, so it may refuse a request
without waiting for the upload; a filter that reads the body says so with `@ReadsEntity` on its class.
`RequestCompletion` adds a stage before the response goes out and one after the request has ended, which is where a
unit of work commits and closes.

## Waiting

A request that waits holds no thread on any platform. There are three ways to wait:

* a method returns a `Future`, as `save` above;
* a method takes `@Suspended response: AsyncResponse` and resumes it later, with a time-out if it likes;
* a provider uses its counterpart that waits: `AsyncContainerRequestFilter`, `AsyncContainerResponseFilter`,
  `AsyncMessageBodyReader`, `AsyncWriterInterceptor`, `AsyncParamConverter`, `AsyncParameterBinder`.

On the JVM a method may also block. `.blocking(false)` on the application's builder tells the deployment that the
platform cannot block, so that a synchronous interceptor before one that waits is reported as a problem there.

With CDI, a callback on a `Future` runs where the future completes. To keep the request's contexts in it, capture
them where the callback is registered; [CDI's guide](../cdi/index.md#keep-the-request-in-a-future) shows how.

## Calling it

A client built with the JSON mapper's feature calls the contract through `calls`. A call is a lambda that calls one
method on its parameter, and gives a `Future` of the result:

```scala src=guides/jax-rs/src/test/scala/guides/rest/RestSuite.scala#test-imports
import com.anjunar.scalaee.rs.client.{ClientRequestContext, ClientRequestFilter, DeferredCalls}
import com.anjunar.scalaee.rs.json.mapper.{JsonMapperFeature, MappedProblems}
import com.anjunar.scalaee.rs.testkit.{RestTestKit, RestTestServer}
```

```scala src=guides/jax-rs/src/test/scala/guides/rest/RestSuite.scala#testkit
val server: RestTestServer = RestTestKit.deploy(Application.builder(Application.mapper)) // no socket

/** The contract, called as a browser calls it. A client's mapper declares no version. */
def notes(filters: AnyRef*): DeferredCalls[NotesApi] =
  val client = filters.foldLeft(server.clientBuilder)(_.register(_)).register(JsonMapperFeature(JsonMapper.permitAll)).build()
  client.target(server.baseUri.toString).calls[NotesApi]
```

```scala src=guides/jax-rs/src/test/scala/guides/rest/RestSuite.scala#calls
val api     = notes()
val created = done(api(_.create(note("First", "scala"))))     // POST /api/notes
val read    = done(api(_.read(created)))                      // GET /api/notes/1: the note's identity is sent
val page    = done(api(_.list(Some("scala"), Paging(1, 10)))) // GET /api/notes?tag=scala&page=1&size=10
```

The contract is written without `Future`, as the server implements it; `calls` gives the `Future` in a client, where
nothing waits, in a browser too. A method that returns a `Future` gives that `Future`. A call that does not compile to
one method of the trait is a compile error, and every problem of the trait is reported together when `calls` is made.
A `Cancellation` passed beside the call, `notes(_.read(note), cancellation)`, cancels it.

Client filters add what every call needs, a token for instance:

```scala src=guides/jax-rs/src/test/scala/guides/rest/RestSuite.scala#client-filter
/** Sends who is calling on every call of this client. */
final class CallAs(user: String) extends ClientRequestFilter:
  def filter(context: ClientRequestContext): Unit = context.setHeader("X-User", user)

val reader = notes(CallAs("bob;reader"))
val admin  = notes(CallAs("ann;admin"))
val first  = done(admin(_.create(note("First"))))
assertEquals(intercept[WebApplicationException](done(reader(_.delete(first)))).response.status, 403)
done(admin(_.delete(first))) // 204
```

The other forms of Jakarta's client are there too:

* `client.target(base).path("notes/{id}").resolveTemplate("id", "1").request("application/json").get[Note]` waits
  where it stands, which the JVM allows; `.rx()` before the method gives a `Future`, the only asynchronous form.
* `client.target(base).proxy[Api]` makes a proxy over a trait that carries `@RestClient` and declares its results as
  `Future`s, as RESTEasy's proxies do.
* `ClientBuilder` sets `connectTimeout`, `proxy(host, port)` and `maxResponseBytes`; `client.close()` ends a client.

## Streams of events

> [!IMPORTANT]
> New in 1.2, which is not released yet. [What 1.2 brings](../../start/next.md) says how to try it.

A method that returns an `EventStream[T]` tells its clients what happens, as server-sent events (`text/event-stream`), for as
long as they listen. It is a method of the contract like any other:

```scala src=next/server/src/main/scala/next/Events.scala#events-imports
import com.anjunar.scalaee.rs.sse.{EventHub, EventReader, EventStream, SseEvent}
```

```scala src=next/server/src/main/scala/next/Events.scala#events-contract
@Path("/notices") @Produces("application/json")
trait NoticesApi:
  @GET @Path("/new")
  def added(): EventStream[Notice]
```

The server publishes through an `EventHub`, from wherever it happens, and every open stream gets it:

```scala src=next/server/src/main/scala/next/Events.scala#events-server
class NoticesResource extends NoticesApi:
  def added(): EventStream[Notice] = Notices.hub.events

object Notices:
  val hub = new EventHub[Notice]                 // publish from anywhere: every open stream gets it

  def publish(notice: Notice): Unit = hub.publish(notice)
```

A client opens the stream and is told of each event, in a browser as on the JVM. `open.close()` ends it:

```scala src=next/server/src/main/scala/next/Events.scala#events-client
val open = notices.events(_.added()).foreach(notice => list.add(notice.text.get))
```

A connection that is lost is made again by itself, after a second at first and at most every half minute. An `EventReader` is
told of that too, so that a page can show it:

```scala src=next/server/src/main/scala/next/Events.scala#events-reader
notices.events(_.added()).open(new EventReader[Notice]:
  def onEvent(event: SseEvent[Notice]): Unit    = list.add(event.data.text.get)
  override def onOpen(): Unit                   = status.set("live")         // at first, and after each loss
  override def onLost(cause: Throwable): Unit   = status.set("connecting")   // it comes back by itself
  override def onError(cause: Throwable): Unit  = status.set("refused")      // a 401, a 404: it does not
)
```

* The data is JSON through the mapper, under the method's `@UseView`; a `String` goes as text.
* **Nothing is missed** when the hub keeps some events and the method gives them: `new EventHub[Notice](keep = 100)`, and
  `hub.eventsAfter(last, missed = Some(…))` with `@HeaderParam("Last-Event-ID") last: Option[String]`. The client sends that
  header by itself when it comes back; `missed` goes to one that was away for too long.
* `EventStream { sink => … }` makes a stream of your own. What the function answers runs once when the stream is over.
* **Publish after the commit.** Inside a transaction of the ORM, `Session.current.afterCommit(…)` does that.
* **One stream per page.** A browser keeps six connections to one origin with HTTP/1.1, for all its tabs together, and a
  stream holds one of them.
* Who may listen is decided when the stream is opened. The hub belongs to one process: an application on several servers
  publishes on each.

Jakarta's `Sse`, `SseEventSink` and `SseBroadcaster` are not there. They could not stand in a contract that both sides use.

## Testing

The test kit serves the application on an in-memory floor. Its client calls it in the same process, on every
platform, as the examples above do. Plain requests work too:

```scala src=guides/jax-rs/src/test/scala/guides/rest/RestSuite.scala#raw
assertEquals(server.get("/api/notes/1").status, 200)
assertEquals(server.get("/api/notes/7").status, 404)                    // no note to load
assertEquals(server.get("/api/notes?size=100").status, 400)             // @Max(50) on the bean parameter
val missing = server.get("/api/notes/titled/Nothing")
assertEquals((missing.status, missing.header("Content-Type")), (404, Some("application/problem+json")))
```

`RestTestKit.deploy(builder, canBlock = false)` behaves as Node.js does. With `autoRun = false` the test runs the
server's turns itself (`runQueued`, and `advance` for timers), so an order of interleaved requests can be forced. With
CDI, `RestTestKit.serve(rest.application, rest.turns)` runs the container's application with a request context
around each request, as the [quickstart's test](../../start/quickstart.md#6-test-it) does.

## Serving

Without CDI, `SeBootstrap.start` puts the application behind a servlet on Servlet's server:

```scala src=guides/jax-rs/src/main/scala/guides/rest/Main.scala#serve-imports
import com.anjunar.scalaee.rs.servlet.SeBootstrap
```

```scala src=guides/jax-rs/src/main/scala/guides/rest/Main.scala#serve
def start(port: Int): SeBootstrap.Instance =
  val application = Application.builder(Application.mapper).build() // every problem of the deployment at once
  Await.result(SeBootstrap.start(application, SeBootstrap.Configuration(port = port)), 10.seconds)
```

```scala src=guides/jax-rs/src/test/scala/guides/rest/RestSuite.scala#serve-use
val running = Main.start(0) // any free port
try
  val client = java.net.http.HttpClient.newHttpClient()
  val get    = java.net.http.HttpRequest.newBuilder(running.baseUri.resolve("notes")).build()
  val answer = client.send(get, java.net.http.HttpResponse.BodyHandlers.ofString())
  assertEquals((answer.statusCode, answer.body), (200, "[]"))
finally done(running.stop())
```

`SeBootstrap.Configuration` also takes the host, the context path and functions that adjust the server and the
deployment. `RestServlet` is the servlet itself, for a deployment you build by hand.

With CDI, `scala-ee-jax-rs-cdi` adds the REST servlet to the deployment Servlet's CDI module starts. A resource class
takes its beans through its primary constructor:

```scala src=quickstart/server/src/main/scala/quickstart/TasksResource.scala#resource
/** The resource: the contract's paths and media types, implemented. CDI gives it the store. */
class TasksResource(store: TaskStore) extends TasksApi:

  override def list(): Future[Seq[Task]] = Future.successful(store.all)

  override def add(task: Task): Future[Task] = Future.successful(store.add(task))
```

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#application
/** The REST application: every resource under `/api`. */
@ApplicationPath("api")
class Api extends Application
```

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#json
/** Objects travel as JSON. The mapper validates what it reads against the model's constraints. */
@Provider
class Json extends Feature:

  private val mapper =
    val builder = JsonMapper.builder.access(AccessControl.permitAll)
    builder.validation(ValidatorFactory.builder.forMapper(builder).build()).build()

  override def configure(context: FeatureContext): Boolean = JsonMapperFeature(mapper).configure(context)
```

A `@Path` class without a scope is a `@Dependent` bean, made for each request; one that declares a scope keeps it. A
`@Provider` is a `@Singleton` bean and reaches the request through the context beans `UriInfo`, `HttpHeaders`,
`Request`, `SecurityContext` and `ResourceInfo`. Every deployment problem is a CDI deployment problem, so
`cdiValidate` fails the build of a module with a wrong resource method.

## Recipes

### Link to a resource method

`Links.to` takes a call apart at compile time; the application expands the method's template with the arguments of
its path parameters and adds its query parameters, a bean parameter's among them. An entity becomes its identity:

```scala src=guides/jax-rs/src/test/scala/guides/rest/RestSuite.scala#links
val application = Application.builder(Application.mapper).build()
val read        = application.link(Links.to[Notes](_.read(first)))       // the note becomes its id
val page        = application.link(Links.to[Notes](_.list(Some("scala"), Paging(2, 10))))
assertEquals(read.toString, "GET /api/notes/1")
assertEquals(page.href, "/api/notes?tag=scala&page=2&size=10")
```

`link.method.annotations` carries the method's policy annotations, so a page can offer a link only to a caller who
may follow it. `.variable(name, value)` sets a path variable that no argument names.

### Call a resource method outside HTTP

`application.invoker(method).invoke(args*)` calls a resource method as a request would make its instance, with the
same interceptors and validation of parameters, but without matching, filters and exception mappers: an exception
reaches the caller, a `Future` stays one. A tool behind one endpoint, or a job, uses it. Outside every request, activate
a request context first with CDI's `RequestContextController`.

### Check that a client still fits the server

`ClientContracts.compare` of the test kit compares a client trait with the server's resource model and names what
has drifted, one line per mismatch.

### Accept a `/` in a path parameter

A client sends a `/` inside a path parameter as `%2F`. Servlet's server refuses that with 400 unless it sets
`ServerOptions.AllowEncodedSlash`, which `SeBootstrap.Configuration(server = …)` can set.

## What differs from Jakarta EE

* **Zero runtime scanning.** Resources and providers come from build-time descriptors, and the complete route model
  validates up front — surfacing every ambiguity, bad template, and missing converter together before the first request.
* **`@Context` is method-parameter only.** Field and setter injection are removed; under CDI, resources and providers
  receive both beans and request context objects through their primary constructor.
* **Non-blocking `Future` primitives.** Every extension point that may perform I/O offers an `Async*` twin returning
  `Future` for Node.js portability; the client replaces `AsyncInvoker` and `InvocationCallback` with `.rx()` and
  `calls`.
* **Shared client/server contract traits.** Resource classes inherit paths and annotations directly from a shared trait
  that the typed client invokes verbatim.
* **Idiomatic Scala types.** `Option` replaces `null`, immutable `Seq` and `Map` replace mutable collections,
  `FiniteDuration` replaces timeout longs, and Reflection's `Type` replaces `Class` / `java.lang.reflect.Type`.
* **Intentionally omitted:** `ContextResolver`, `RuntimeDelegate`, SPI service lookups, XML / JAXB, Jackson / JSON-B,
  EJB, and `@RolesAllowed` (authorization lives cleanly in request filters). Sub-resource locators, `ResourceContext`,
  and `EntityPart` are not implemented yet; server-sent events come with 1.2, as [`EventStream`](#streams-of-events).
* **Additions:** public inspectable resource model, typed parameter binders, deployment reports, RFC 9457 problem
  details, JSON Mapper views and prepared merges, in-memory `RestTestKit`, compiler-checked `Links.to`, and out-of-HTTP
  method invocation.

Where the same request gets another answer than RESTEasy gives, the repository's
`docs/differences-from-resteasy.md` lists each case and why.

<!-- pages: written by docsSync -->

---

[← Servlet](../servlet/index.md) · [Contents](../../SUMMARY.md) · [ORM →](../orm/index.md)
