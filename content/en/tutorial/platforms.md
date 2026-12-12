# 9. Three platforms

The blog's server is one code base that runs on Node.js, on the JVM and as a GraalVM native image. This chapter shows
what differs between them, how the build makes each, and what was measured.

## One server, two rows

```sbt src=blog/build.sbt#backend
lazy val backend = projectMatrix
  .in(file("backend"))
  .withId("backend")
  .dependsOn(model)
  .enablePlugins(ScalaEeCdiPlugin)
  .settings(
    name            := "scala-ee-blog-backend",
    reflectionScope := ReflectionScope.Annotated,
    cdiApplication  := true,
    libraryDependencies ++= Seq(
      "scala-ee-servlet", "scala-ee-servlet-cdi", "scala-ee-jax-rs", "scala-ee-jax-rs-cdi", "scala-ee-jax-rs-servlet",
      "scala-ee-jax-rs-json-mapper", "scala-ee-json-mapper-cdi", "scala-ee-json-mapper-time",
      "scala-ee-json-mapper-validation-cdi", "scala-ee-validation-cdi", "scala-ee-orm-core", "scala-ee-orm-cdi",
      "scala-ee-orm-rs", "scala-ee-orm-rs-json", "scala-ee-orm-json-mapper", "scala-ee-orm-validation",
      "scala-ee-orm-ddl", "scala-ee-security", "scala-ee-security-cdi", "scala-ee-mail", "scala-ee-mail-smtp"
    ).map(name => "com.anjunar" %% name % scalaEeV) :+ munit,
    Compile / mainClass := Some("com.anjunar.blog.server.ServerMain")
  )
  .jvmPlatform(
    scalaVersions = Seq(scalaV),
    settings = Seq(
      libraryDependencies ++= Seq(
        "com.anjunar"    %% "scala-ee-orm-jdbc" % scalaEeV,
        "org.postgresql"  % "postgresql"        % "42.7.13"
      ),
      run / fork := true
    )
  )
  .jsPlatform(
    scalaVersions = Seq(scalaV),
    settings = Seq(libraryDependencies ++= Seq("com.anjunar" %% "scala-ee-orm-node" % scalaEeV, secureRandom)) ++
      wasmLinking
  )
```

`projectMatrix` builds the module twice: `backend` for the JVM, `backendJS` for Scala.js. The code in
`src/main/scala` is common, the files in `src/main/scalajvm` and `src/main/scalajs` are each platform's own. The
dependencies are the same family modules, except the database driver: `scala-ee-orm-jdbc` with pgJDBC on the JVM,
`scala-ee-orm-node` with node-postgres on Node.js.

The Node.js program is linked to WebAssembly with JSPI:

```sbt src=blog/build.sbt#wasm
/** WebAssembly with JSPI, an ES module (`main.mjs`), as Scala EE Servlet and the ORM link their Node.js programs. */
lazy val wasmLinking = Seq(
  scalaJSUseMainModuleInitializer := true,
  scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule)
    .withESFeatures(_.withESVersion(ESVersion.ES2022).withUseWebAssembly(true))
    .withOutputPatterns(OutputPatterns.fromJSFile("%s.mjs"))
    .withWasmFeatures(_.withUseJSPI(true)))
)
```

JSPI lets WebAssembly code wait for a JavaScript promise as if the call blocked. The ORM's session waits for
PostgreSQL that way, and so does every request: the code reads the same as on the JVM, while Node.js's event loop
serves other requests during the wait.

## What each platform supplies

The common code calls a few small objects that each platform implements: `Env` (the environment), `Crypto` (random
tokens, SHA-256, PBKDF2), `Files`, `Inflate`, `Background` (work after a request), `MailTransport` and
`DatabaseSource`. The mail connection, for instance:

```scala src=blog/backend/src/main/scalajvm/com/anjunar/blog/server/platform/Platform.scala#mail-transport
/** The SMTP relay's connection: the JDK's sockets and TLS. */
object MailTransport:
  def connector(): Connector = new JsseConnector()
```

```scala src=blog/backend/src/main/scalajs/com/anjunar/blog/server/platform/Platform.scala#mail-transport
object MailTransport:
  def connector(): Connector = new NodeSmtpConnector
```

On the JVM it is Scala EE Mail's `JsseConnector`; on Node.js the blog's own connector over `node:net` and `node:tls`,
about 160 lines. Everything else, CDI, Servlet, JAX-RS, the ORM, the mapper, Validation, Security and Mail, is the
family's code on both.

## Starting

On the JVM and in the native image:

```scala src=blog/backend/src/main/scalajvm/com/anjunar/blog/server/ServerMain.scala#main-jvm
def main(args: Array[String]): Unit =
  try
    val container = SeContainerInitializer().initialize()
    val database  = container.select[Database].get
    database.ping()
    Bootstrap.run(container)
    val running = container.beanManager.getExtension[ServletCdiExtension].running
      .getOrElse(throw new IllegalStateException("Servlet's CDI module started no server"))
    val listeners = Await.result(running.listening, Duration(60, "s"))
    listeners.foreach(l => println(s"Scala EE Blog on ${l.protocol}://${l.address.host}:${l.address.port}/"))
  catch
    case error: Throwable =>
      System.err.println(s"The server did not start: $error")
      error.printStackTrace()
      System.exit(1)
```

On Node.js the same steps run inside one `js.async` turn, so that the start may wait for PostgreSQL in direct style as
every request does:

```scala src=blog/backend/src/main/scalajs/com/anjunar/blog/server/ServerMain.scala#main-node
def main(args: Array[String]): Unit =
  val done = js.async {
    Suspension.addInterceptor(suspensions)
    // Every wait for PostgreSQL is one of Servlet's suspensions, also those before the REST provider opens a unit.
    com.anjunar.scalaee.orm.spi.Waits.add(com.anjunar.scalaee.orm.rs.OrmRest.suspension)
    val container = SeContainerInitializer().initialize()
    val database  = container.select[Database].get
    database.ping()
    Bootstrap.run(container)
    val running = container.beanManager.getExtension[ServletCdiExtension].running
      .getOrElse(throw new IllegalStateException("Servlet's CDI module started no server"))
    import scala.scalajs.js.JSConverters.*
    import scala.concurrent.ExecutionContext.Implicits.global
    val listeners = js.await(running.listening.toJSPromise)
    listeners.foreach(l => println(s"Scala EE Blog on ${l.protocol}://${l.address.host}:${l.address.port}/"))
  }
```

`SeContainerInitializer().initialize()` starts CDI; Servlet's CDI integration starts the HTTP server with the
application's servlets, filters and the REST API. On Node.js the first lines register Servlet's suspension with the
ORM, so that every wait for PostgreSQL lets the event loop go on, also a wait before a request's unit of work opens. On Node.js one setting more makes the engine serve requests in direct
style:

```scala src=blog/backend/src/main/scalajs/com/anjunar/blog/server/ServerMain.scala#direct-style
/** Node.js's own setting: Servlet's engine serves requests in direct style, so that a request waits for PostgreSQL as
  * if it blocked while the event loop serves the others.
  */
@com.anjunar.scalaee.cdi.inject.Singleton
class NodeProducers:
  @com.anjunar.scalaee.cdi.inject.Produces
  def directStyle(): com.anjunar.scalaee.servlet.cdi.HttpServerCustomizer =
    builder => builder.setOption(com.anjunar.scalaee.http.ServerOptions.DirectStyle, true)
```

## Building and running

```powershell
npm ci
sbt --server -batch assets
npm start
```

`assets` links the Node.js server, the pages for the server's rendering and the browser's bundle under `target/app`;
`npm start` runs the server on Node.js. The server reads its settings from the environment (`BLOG_DATABASE_URL`,
`BLOG_ADMIN_EMAIL`, `BLOG_ADMIN_PASSWORD`, the SMTP relay's `BLOG_SMTP_*`) and listens on port 8095. `assetsRelease`
links with the optimizer, as for a measurement; `jvmClasspath` writes the JVM server's class path, from which
`bench/native-image.ps1` builds the native image.

## What was measured

The three servers were measured alike on one machine (i7-14700KF, Windows 11, 11 December 2026), against the same
PostgreSQL, with the server on the performance cores and the load generator on the efficiency cores.

**Start**, from the process's start to the open port, with the schema checked:

| | Node.js | JVM | Native image |
|---|---:|---:|---:|
| ready after | 453 ms | 911 ms | 93 ms |
| memory after the start | 121 MB | 262 MB | 35 MB |

**Requests per second** under load (the post list and one post read from the database):

| | Node.js | JVM | Native image |
|---|---:|---:|---:|
| post list, 1 connection | 1 363 | 1 511 | 1 257 |
| post list, 32 connections | 2 214 | 36 618 | 12 929 |
| one post, 32 connections | 2 335 | 21 470 | 7 258 |
| a rendered page, 8 connections | 284 | (shell) | (shell) |

* **One connection**: the three are close, half a millisecond to under a millisecond per database row request.
* **Many connections**: Node.js serves on one event loop and stays near 2 000 requests per second; the JVM spreads
  over the cores; the native image reaches about a third of the JVM, with Serial GC (the only collector on Windows)
  and no JIT.
* **Start and memory**: the native image is ready in under a tenth of a second with 35 MB.
* **Bytes on Node.js** cost about 75 ns each: Scala arrays in WebAssembly are not typed arrays, and copying them to
  Node.js's buffers goes byte by byte. A 128 KB file takes 10 ms.
* **Pages on Node.js** take about 15 ms each to render.

The scripts and all the numbers are in the blog's `bench/README.md`. The [background](../background/index.md) compares
the platforms further.

That is the whole blog. The [guides](../guides/index.md) go deeper into each member it used.

<!-- pages: written by docsSync -->

---

[← 8. Rendering on the server](server-rendering.md) · [Contents](../SUMMARY.md) · [Guides →](../guides/index.md)
