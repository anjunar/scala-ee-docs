# CDI

Scala EE CDI brings CDI 4.1's dependency-injection model to Scala 3 — beans, scopes, producers, qualifiers, events,
interceptors, decorators, and portable extensions. Beans come from Reflection's compile-time registry instead of
classpath scanning, and `cdiValidate` verifies the entire deployment graph during the build so missing dependencies fail
before the process ever boots.

## What it is for

CDI wires an application from independent components. Declare dependencies in a class's primary constructor; the
container resolves them, manages each bean across its scope lifetime, and runs disposers on shutdown. Every server
library plugs straight into it: Servlet boots the HTTP server, JAX-RS registers resources and providers, ORM manages
per-request units of work, and Security activates authentication mechanisms.

It fills the role of CDI 4.1 (Weld), keeping familiar annotations and concepts (`@ApplicationScoped`, `@RequestScoped`,
`@Produces`, `Instance`, `Event`, interceptors, `BeanManager`) expressed in idiomatic Scala 3 types.

## The build

```sbt src=guides/project/plugins.sbt#cdi-plugin
addSbtPlugin("com.anjunar" % "sbt-scala-ee-cdi" % "1.1.0")
```

```sbt src=guides/build.sbt#cdi
lazy val cdi = project
  .in(file("cdi"))
  .enablePlugins(ScalaEeCdiPlugin) // brings Reflection's plug-in, the container and its validation
  .settings(
    cdiApplication                := true, // this module assembles the deployment: validate it before run and test
    reflectionScope               := ReflectionScope.Annotated,
    ReflectTest / reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(ee("scala-ee-cdi-testkit") % Test, munit)
  )
```

Every module that declares beans enables `ScalaEeCdiPlugin`; the one that assembles the application also sets
`cdiApplication := true`. Before `run`, `test` and `package` of that module, `cdiValidate` starts the deployment in a
forked JVM and fails the build on a problem:

```text
[info] cdiValidate[cdi]: forked JVM in 398 ms, exit 0
[info] summary level=application beans=15 errors=0 warnings=0 bootstrap-ms=226
```

`compile` does not validate, so editing and compiling cost nothing extra. `ReflectionScope.Annotated` describes the
classes CDI's discovery needs and leaves the rest out; for the test sources it keeps the test framework's classes out of
the registry.

## Beans and injection

```scala src=guides/cdi/src/main/scala/guides/cdi/Beans.scala#imports
import com.anjunar.scalaee.annotation.{PostConstruct, PreDestroy, Priority}
import com.anjunar.scalaee.cdi.context.{ApplicationScoped, Dependent, RequestScoped}
import com.anjunar.scalaee.cdi.event.{Event, Observes, Startup}
import com.anjunar.scalaee.cdi.inject.{Disposes, Instance, Named, Produces, Qualifier, Qualifiers, Singleton}
import com.anjunar.scalaee.cdi.interceptor.{AroundInvoke, Interceptor, InterceptorBinding, InvocationContext}
```

```scala src=guides/cdi/src/main/scala/guides/cdi/Beans.scala#beans
trait Greeting:
  def text(name: String): String

@ApplicationScoped class FriendlyGreeting extends Greeting:
  def text(name: String): String = s"Hello, $name!"

@Singleton object Settings:
  @Produces @Named("audience") val audience: String = "Scala EE"

@Dependent class Greeter(greeting: Greeting, @Named("audience") audience: String):
  def greet(): String = greeting.text(audience)
```

- A class with a scope annotation is a bean. Every scope annotation defines a bean, `@Singleton` included, and so does
  `@Interceptor` and `@Decorator`.
- The primary constructor is the bean constructor and needs no `@Inject`. A `using` clause is an injection point too.
- An `object` can be a bean; its producers provide values the container cannot construct, such as a `String`.
- `FriendlyGreeting` is application-scoped: `Greeter` receives a client proxy, and the instance is created at the first
  call.

The program starts the container and asks it for a bean:

```scala src=guides/cdi/src/main/scala/guides/cdi/Main.scala#main
import com.anjunar.scalaee.cdi.se.SeContainerInitializer

object Main:
  def main(args: Array[String]): Unit =
    val container = SeContainerInitializer().initialize() // discovers, validates and starts
    try println(container.select[Greeter].get.greet())    // Hello, Scala EE!
    finally container.close()
```

An application on Servlet rarely calls `select`: the HTTP server, the resources and the providers are beans, and the
container builds them all.

## Scopes

| Scope | One instance per | Injected as |
|---|---|---|
| `@Dependent` | injection point; destroyed with the bean it was injected into | the instance |
| `@Singleton` | container | the instance |
| `@ApplicationScoped` | container, created at the first call | a client proxy |
| `@RequestScoped` | request: an HTTP request, or a block the code activates | a client proxy |
| `@SessionScoped` | HTTP session, driven by Servlet's CDI module | a client proxy |

A client proxy looks up the current instance on every call, which is how an application-scoped bean can hold a
request-scoped one. Scala EE Reflection generates the proxies at build time: a proxy over the bean's traits, or a
subclass of the bean's class where Reflection proves that constructing it has no effects.

> [!IMPORTANT]
> Keep the body of a normal-scoped class inert: dependencies through the constructor, derived state in a `lazy val` or
> a `def`, loggers in the companion object. A `val` computed in the body, or an `@Inject var`, rules out a proxy of the
> class, and the build reports `C205` where such a class is injected by its class. Injecting a trait it implements, or
> making it `@Singleton`, works as well.

## Qualifiers

Where several beans have a type, a qualifier chooses:

```scala src=guides/cdi/src/main/scala/guides/cdi/Beans.scala#qualifier
@Qualifier final class Formal extends StaticAnnotation

@Formal @ApplicationScoped class FormalGreeting extends Greeting:
  def text(name: String): String = s"Good day, $name."

@Dependent class Reception(@Formal greeting: Greeting):
  def welcome(name: String): String = greeting.text(name)
```

An injection point without a qualifier means `@Default`, which `FormalGreeting` does not have; so `Greeter` still gets
`FriendlyGreeting`, and `Reception` gets `FormalGreeting`. Type arguments are matched exactly, as in CDI.

## Producers and disposers

A producer creates a bean the container cannot construct itself; a disposer destroys it when its scope ends:

```scala src=guides/cdi/src/main/scala/guides/cdi/Beans.scala#producer
trait Connection:
  def query(sql: String): Seq[String]
  def close(): Unit

final class FakeConnection(val url: String) extends Connection:
  var open = true
  def query(sql: String): Seq[String] = Seq(s"$url: $sql")
  def close(): Unit                   = open = false

/** One connection per request, closed when the request ends. */
@Singleton class Connections:
  val closed = ArrayBuffer.empty[String]

  @Produces @RequestScoped def connection(): Connection = FakeConnection("db://orders")

  def close(@Disposes connection: Connection): Unit =
    connection.close()
    closed += "closed"
```

The producer's type is a trait, so the request-scoped bean gets a proxy over it.

## Lifecycle callbacks

```scala src=guides/cdi/src/main/scala/guides/cdi/Beans.scala#lifecycle
@ApplicationScoped class Cache:
  // lazy: the class body stays inert, so the scope can proxy the class itself
  private lazy val entries = scala.collection.mutable.Map.empty[String, String]

  @PostConstruct def warmUp(): Unit = entries("greeting") = "Hello"
  @PreDestroy def flush(): Unit     = entries.clear()

  def get(key: String): Option[String] = entries.get(key)
```

`@PostConstruct` runs after the dependencies are injected, `@PreDestroy` before the instance is destroyed. Both
annotations, and `@Priority`, are in `com.anjunar.scalaee.annotation`.

## Events

```scala src=guides/cdi/src/main/scala/guides/cdi/Beans.scala#events
final case class OrderPlaced(id: Long)

@ApplicationScoped class Orders(placed: Event[OrderPlaced]):
  def place(id: Long): Unit = placed.fire(OrderPlaced(id))

@Singleton class Mailer:
  val confirmed = ArrayBuffer.empty[Long]
  def confirm(@Observes event: OrderPlaced): Unit = confirmed += event.id
```

```scala src=guides/cdi/src/test/scala/guides/cdi/CdiSuite.scala#fire
container.select[Orders].get.place(42)
container.select[Mailer].get.confirmed // ArrayBuffer(42)
```

`fire` calls the observers before it returns, in the order of their `@Priority`. `fireAsync` returns a `Future` and
runs `@ObservesAsync` observers on an `ExecutionContext`. An observer can take qualifiers, and an observer with
`notifyObserver = Reception.IfExists` is called only where its bean exists already. With the ORM's CDI module, an
observer with `during = TransactionPhase.AfterSuccess` runs after the transaction commits.

## Interceptors

An interceptor binding is an annotation; the interceptor runs around every business method of a class or method that
carries it:

```scala src=guides/cdi/src/main/scala/guides/cdi/Beans.scala#interceptor
/** The binding: a class or method that carries it is intercepted. */
@InterceptorBinding final class Timed extends StaticAnnotation

@Interceptor @Timed @Priority(Interceptor.Priority.Application)
class TimingInterceptor(log: CallLog):
  @AroundInvoke def around(context: InvocationContext): Any =
    val started = System.nanoTime()
    try context.proceed()
    finally log.record(context.member.map(_.name).getOrElse("?"), System.nanoTime() - started)

@Singleton class CallLog:
  val calls = ArrayBuffer.empty[String]
  def record(member: String, nanos: Long): Unit = calls += member

@Timed @ApplicationScoped class Reports:
  def monthly(): String = "the monthly report"
```

`@Priority` enables an interceptor and orders it; there is no `beans.xml`. A class that can be extended is intercepted
through a generated subclass, and there a call of the bean on itself (`this.monthly()`) is intercepted too, as in
Quarkus and unlike Weld. Decorators work as in CDI, with a `@Delegate` constructor parameter and `export` for the
methods they forward unchanged.

## Testing

`scala-ee-cdi-testkit` starts a container with exactly the classes a test names, as Weld Testing does. `mock`
replaces the beans of a type and qualifiers by an instance:

```scala src=guides/cdi/src/test/scala/guides/cdi/CdiSuite.scala#testkit-imports
import com.anjunar.scalaee.cdi.testkit.CdiTestKit
import com.anjunar.scalaee.reflection.Reflection
```

```scala src=guides/cdi/src/test/scala/guides/cdi/CdiSuite.scala#mock
val text = CdiTestKit
  .of(Reflection.of[Greeter], Reflection.of[FriendlyGreeting])
  .mock[String]("tests", Named("audience")) // replaces the producer of Settings
  .run(container => container.select[Greeter].get.greet())
// text: "Hello, tests!"
```

`inRequest` and `inSession` run a block with those contexts active:

```scala src=guides/cdi/src/test/scala/guides/cdi/CdiSuite.scala#request
val result = CdiTestKit
  .of(Reflection.of[Connections])
  .run { container =>
    val answer = container.inRequest(container.select[Connection].get.query("select 1"))
    (answer, container.select[Connections].get.closed.toList)
  }
// result: (List("db://orders: select 1"), List("closed")): the request ended, the disposer ran
```

`alternatives(...)` selects `@Alternative` beans for one container, and `start()` returns a container for a test
framework's own fixture.

> [!NOTE]
> With the test kit on the test class path, `SeContainerInitializer().initialize()` and
> `CdiTestKit.performDefaultDiscovery()` find the kit's own extension and fail with `C191` in 1.1.0. Name
> the classes with `CdiTestKit.of(...)`, as above, until that is fixed.

## Recipes

### Look up every bean of a type

`Instance[T]` is programmatic lookup: `get`, `select` with qualifiers or a subtype, and iteration over every bean that
matches. `@Qualifiers.Any` matches every qualifier:

```scala src=guides/cdi/src/main/scala/guides/cdi/Beans.scala#lookup
@Dependent class Greetings(@Qualifiers.Any all: Instance[Greeting]): // every Greeting, whatever its qualifiers
  def every(name: String): Seq[String] = all.iterator.map(_.text(name)).toSeq.sorted
```

### Do something when the application starts

```scala src=guides/cdi/src/main/scala/guides/cdi/Beans.scala#startup
@Singleton class Warmup:
  var started = false
  def onStart(@Observes event: Startup): Unit = started = true
```

`Startup` is fired after the deployment is validated, with the application context active; `Shutdown` before the
container stops.

### Keep the request in a `Future`

A request context is active on the thread that activated it, and nowhere else. A task that runs elsewhere takes the
contexts with it:

```scala src=guides/cdi/src/test/scala/guides/cdi/CdiSuite.scala#propagate
val request = Contexts.snapshot() // the contexts active here, in the request
val rows    = Future(request.run(connection.query("select 2"))) // the task runs in them
```

`Contexts.propagating(ec)` wraps an execution context so that every task takes the contexts of the code that submits
it; `Contexts.capturing(ec)` takes them once, when it is made, which suits callbacks registered on a pending `Future`.
A context that ended before the task runs is inactive in it, and a client proxy called there raises
`ContextNotActiveException`.

### Read what the build found

`sbt cdiReport` writes every bean with its types, qualifiers and scope, what each injection point resolves to, the
observers, interceptors, decorators and the proxy each bean got. When the deployment is wrong, `cdiValidate` names the
problem and its place:

```text
[error] C201 error hello.Greeter(greeting): unsatisfied dependency: no bean has the type Greeting and the qualifiers @Default
```

Every problem has a code (`C201` unsatisfied, `C202` ambiguous, `C205` unproxyable, and the others in the
[reference](../../reference/index.md)). `cdiStrict := true` makes warnings fail the build.

### Run it in a native image or on Node.js

The container needs no reachability metadata: build the image with `native-image` from `Runtime / fullClasspath`. On
Scala.js and Scala Native the same module builds as a `projectMatrix` row with the platform's plug-in; validation
still runs in a forked JVM. An application that wants the fastest start of a native image adds
`--initialize-at-build-time=com.anjunar.scalaee,scala,<its packages>`, and the image builder runs discovery and
validation once.

## What differs from Jakarta EE

- **No classpath scanning, no `beans.xml`.** Beans come from Reflection's build-time registry; alternatives,
  interceptors, and decorators activate cleanly via `@Priority`.
- **Build-time deployment validation.** Unsatisfied dependencies, ambiguous beans, and unproxyable normal scopes fail
  `test`, `run`, and `package` with stable diagnostic codes (`C201`, `C202`, `C205`).
- **Native Scala types.** `Option` replaces `null`, `Future` replaces `CompletionStage`, and Reflection's `Type`
  replaces `java.lang.reflect.Type`.
- **Scala annotations exclusively.** `jakarta.*` annotations are ignored; CDI annotations placed on traits trigger
  warning `C301`.
- **Implicit primary-constructor injection.** No `@Inject` is required on the primary constructor.
- **Compile-time proxies.** Normal-scoped classes receive generated subclass proxies when construction is inert (and
  self-invocation on intercepted subclasses is intercepted, matching Quarkus rather than Weld).
- **Intentionally omitted:** `@New`, `@Specializes`, passivation, Expression Language, `@Interceptors`,
  `@ConversationScoped`, abstract decorators, and build-compatible extensions.

CDI's guide for Weld users, [differences from Weld](https://github.com/anjunar/scala-ee-cdi/blob/master/docs/differences-from-weld.md),
lists every difference with the reason behind it, and the measurements against Weld 6.

<!-- pages: written by docsSync -->

---

[← The Property Policy](../property/policy.md) · [Contents](../../SUMMARY.md) · [Validation →](../validation/index.md)
