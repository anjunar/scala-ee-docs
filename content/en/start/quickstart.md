# Quickstart

From an empty directory to a validated REST endpoint and a live browser page calling it — sharing one model and one
typed contract across server, browser, and tests in about fifteen minutes.

## What you need

- **JDK 25** and **sbt 2.1.2** (the build pulls Scala 3.9.0 and Scala.js 1.23.0 automatically).
- Any modern browser.

Every code block below is complete, imports included, and goes into the file its title names. The finished project is
[examples/quickstart](https://github.com/anjunar/scala-ee-docs/tree/master/examples/quickstart) on GitHub; the
documentation's build compiles and tests it. To start from a generated project instead, run
`sbt new anjunar/scala-ee.g8`.

The layout separates the application into three small modules:

| Module | Target | Role |
|---|---|---|
| `shared` | JVM + Scala.js | `Task` model with `Property` fields and validation annotations; `TasksApi` REST trait |
| `server` | JVM | CDI container, in-memory `TaskStore`, JAX-RS resource, JSON/validation pipeline, and HTTP server |
| `client` | Browser (Scala.js) | Reactive `TaskList` UI component with live form validation and typed calls to `TasksApi` |

## 1. The build

Three files define the build. `project/build.properties` pins sbt:

```text title=project/build.properties
sbt.version=2.1.2
```

`project/plugins.sbt` enables Scala.js plus two Scala EE plug-ins: Reflection generates class descriptors from TASTy at
compile time, and CDI validates the entire bean graph before the server boots.

```sbt src=quickstart/project/plugins.sbt#plugins
addSbtPlugin("org.scala-js" % "sbt-scalajs"             % "1.23.0")
addSbtPlugin("com.anjunar"  % "sbt-scala-ee-reflection" % "1.1.0")
addSbtPlugin("com.anjunar"  % "sbt-scala-ee-cdi"        % "1.1.0")
```

`build.sbt` wires the three modules with `projectMatrix` so `shared` compiles once for the JVM and once for Scala.js:

```sbt src=quickstart/build.sbt#build
import org.scalajs.linker.interface.ModuleKind

val scala3  = "3.9.0"
val scalaEe = "1.1.0"

ThisBuild / scalaVersion := scala3
ThisBuild / organization := "example"

def ee(name: String) = "com.anjunar" %% name % scalaEe

/** The model and the REST contract: compiled for the JVM (the server) and for Scala.js (the browser). */
lazy val shared = projectMatrix
  .in(file("shared"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(ee("scala-ee-property"), ee("scala-ee-validation"), ee("scala-ee-jax-rs-api"))
  )
  .jvmPlatform(scalaVersions = Seq(scala3))
  .jsPlatform(scalaVersions = Seq(scala3))

/** The server: CDI starts Servlet's engine with the REST application. */
lazy val server = project
  .in(file("server"))
  .dependsOn(shared.jvm(scala3))
  .enablePlugins(ScalaEeCdiPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    cdiApplication  := true,
    libraryDependencies ++= Seq(
      ee("scala-ee-servlet-cdi"),
      ee("scala-ee-jax-rs"),
      ee("scala-ee-jax-rs-cdi"),
      ee("scala-ee-jax-rs-servlet"),
      ee("scala-ee-jax-rs-json-mapper"),
      ee("scala-ee-json-mapper-validation"),
      ee("scala-ee-validation-property"),
      ee("scala-ee-jax-rs-testkit") % Test,
      "org.scalameta" %% "munit" % "1.2.0" % Test
    ),
    Compile / run / fork          := true,
    Compile / run / baseDirectory := (ThisBuild / baseDirectory).value
  )

/** The browser's program: one ES module in `public/`, beside `index.html`. */
lazy val client = project
  .in(file("client"))
  .dependsOn(shared.js(scala3))
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-browser"),
      ee("scala-ee-ui-browser-forms"),
      ee("scala-ee-jax-rs-json-mapper")
    ),
    scalaJSUseMainModuleInitializer := true,
    scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule)),
    Compile / fastLinkJS / scalaJSLinkerOutputDirectory := (ThisBuild / baseDirectory).value / "public" / "js"
  )
```

Setting `reflectionScope := ReflectionScope.Annotated` instructs Reflection to emit descriptors only for classes carrying
a family annotation and the types reachable from their signatures, keeping metadata lean for both native images and
browser bundles.

## 2. The model and the contract

A `Task` stores its state in `Property` holders rather than plain `var`s. That single choice lets UI forms observe
keystrokes, Validation check constraints on both sides, and JSON Mapper read and write fields without separate DTOs.

```scala src=quickstart/shared/src/main/scala/quickstart/Task.scala#task
package quickstart

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.validation.constraints.{NotBlank, Size}

/** Something to do. Its state lives in properties, which a form binds to and the JSON mapper reads and writes. */
@reflect
class Task:

  @NotBlank
  @Size(max = 80)
  val title = Property("")

  val done = Property(false)
```

Next, define the REST contract as a Scala trait annotated with JAX-RS. Paths, HTTP verbs, and media types live in this
one place — nowhere else.

```scala src=quickstart/shared/src/main/scala/quickstart/TasksApi.scala#contract
package quickstart

import com.anjunar.scalaee.rs.*

import scala.concurrent.Future

/** The REST contract: the server's resource class implements it, the browser calls it. */
@Path("/tasks")
trait TasksApi:

  @GET
  @Produces("application/json")
  def list(): Future[Seq[Task]]

  @POST
  @Consumes("application/json")
  @Produces("application/json")
  def add(task: Task): Future[Task]
```

Both files live in `shared/src/main/scala/quickstart`, compiled identically for the server and the browser.

## 3. The server

The server implements `TasksApi` with zero repeated route annotations. CDI instantiates `TasksResource` per request and
injects the application-scoped `TaskStore` through its primary constructor. Both classes go into
`server/src/main/scala/quickstart/TasksResource.scala`.

```scala src=quickstart/server/src/main/scala/quickstart/TasksResource.scala#store
package quickstart

import com.anjunar.scalaee.cdi.context.ApplicationScoped

import scala.concurrent.Future

/** The tasks, kept in memory: one bean for the whole application. */
@ApplicationScoped
class TaskStore:
  private var tasks = Vector.empty[Task]

  def all: Seq[Task] = synchronized(tasks)

  def add(task: Task): Task = synchronized {
    tasks = tasks :+ task
    task
  }
```

```scala src=quickstart/server/src/main/scala/quickstart/TasksResource.scala#resource
/** The resource: the contract's paths and media types, implemented. CDI gives it the store. */
class TasksResource(store: TaskStore) extends TasksApi:

  override def list(): Future[Seq[Task]] = Future.successful(store.all)

  override def add(task: Task): Future[Task] = Future.successful(store.add(task))
```

Four small declarations in `Server.scala`, beside `TasksResource.scala`, wire the rest. The file starts with the imports
of all four:

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#imports
package quickstart

import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}
import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.http.ResourceManager
import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.json.mapper.spi.AccessControl
import com.anjunar.scalaee.json.mapper.validation.{forMapper, validation}
import com.anjunar.scalaee.rs.ApplicationPath
import com.anjunar.scalaee.rs.core.{Application, Feature, FeatureContext}
import com.anjunar.scalaee.rs.ext.Provider
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.servlet.cdi.DeploymentCustomizer
import com.anjunar.scalaee.validation.ValidatorFactory
```

First, mount all REST resources under `/api`:

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#application
/** The REST application: every resource under `/api`. */
@ApplicationPath("api")
class Api extends Application
```

Enable JSON binding with automatic constraint validation on every incoming payload:

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#json
/** Objects travel as JSON. The mapper validates what it reads against the model's constraints. */
@Provider
class Json extends Feature:

  private val mapper =
    val builder = JsonMapper.builder.access(AccessControl.permitAll)
    builder.validation(ValidatorFactory.builder.forMapper(builder).build()).build()

  override def configure(context: FeatureContext): Boolean = JsonMapperFeature(mapper).configure(context)
```

Serve the static browser bundle from `public/`:

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#files
/** The browser's files: `public/` beside the build, `index.html` at `/`. */
@Singleton
class Web:
  @Produces
  def files: DeploymentCustomizer =
    _.setResourceManager(ResourceManager.directory("public")).setWelcomePages("index.html")
```

Finally, boot CDI. Starting the container discovers every bean, resource, and provider from Reflection's build-time
registry, and `scala-ee-servlet-cdi` starts the HTTP server on port 8080:

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#main
object Server:
  def main(args: Array[String]): Unit =
    SeContainerInitializer().initialize()
    println("Tasks on http://localhost:8080/")
```

Start the server and exercise the endpoint:

```sh
sbt server/run
curl -i -X POST -H "Content-Type: application/json" -d '{"title":"Write the docs"}' http://localhost:8080/api/tasks
curl http://localhost:8080/api/tasks
```

```json
[{"title":"Write the docs","done":false}]
```

Send an empty title and the pipeline rejects it with HTTP 400 and an RFC 9457 problem document pinpointing the field
and violated constraint:

```json
{
  "type": "/problems/validation-failed",
  "title": "Bad Request",
  "status": 400,
  "detail": "The request contains invalid values",
  "instance": "/api/tasks",
  "errors": [
    {
      "path": ["title"],
      "code": "constraint",
      "message": "must not be blank",
      "template": "{scalaee.validation.NotBlank.message}",
      "constraint": "com.anjunar.scalaee.validation.constraints.NotBlank",
      "parameters": {}
    }
  ]
}
```

> [!NOTE]
> Before launching the server, `cdiValidate` verifies the whole deployment in a forked JVM. Its warning `C301` about
> `@Path` on the trait `TasksApi` is harmless: CDI notes that it ignores annotations on traits, whereas JAX-RS
> intentionally reads `@Path` from the shared contract trait. From 1.2 on it is no longer given.

## 4. The page

The browser interface is a single Scala EE UI component. `shown` holds the tasks in a `ListProperty`, and `form(draft)`
binds directly to a `Task` instance. `input(_.title)` checks `@NotBlank` and `@Size` live as the user types — using the
exact same constraints enforced on the server. This file and the next go into `client/src/main/scala/quickstart`.

```scala src=quickstart/client/src/main/scala/quickstart/TaskList.scala#component
package quickstart

import com.anjunar.scalaee.property.ListProperty
import com.anjunar.scalaee.rs.client.DeferredCalls
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.html.AttributeDsl.{placeholder, placeholder_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.statement.foreach

import scala.concurrent.ExecutionContext

/** The page: a form over a new task, and the list of the tasks the server keeps. */
final class TaskList(tasks: DeferredCalls[TasksApi]) extends ElementComponent:
  val tagName = "main"

  private val shown = ListProperty[Task]()

  override def compose(): Unit =
    given ExecutionContext = environment.executionContext
    tasks(_.list()).foreach(shown.setAll)

    render(this) {
      heading(1) { text("Tasks") {} }

      val draft = new Task
      form(draft) { mounted ?=>
        val title = input(_.title) { placeholder = "What needs doing?" }
        button("Add") { buttonType("submit") }
        paragraph { text(title.messages.map(_.mkString(" "))) {} }

        on("submit") { _ =>
          if mounted.validate() then
            val task = new Task
            task.title.set(draft.title.get)
            tasks(_.add(task)).foreach { saved =>
              shown.add(saved)
              draft.title.set("")
              mounted.resetInteractionState()
            }
        }
      }

      ul {
        foreach(shown) { task => li { text(task.title) {} } }
      }
    }
```

`tasks(_.list())` and `tasks(_.add(task))` compile directly against `TasksApi`: the client reads the trait's
descriptors, dispatches `fetch` requests, and returns typed `Future`s. Entry-point wiring takes three lines:

```scala src=quickstart/client/src/main/scala/quickstart/Client.scala#client
package quickstart

import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.rs.client.ClientBuilder
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.ui.browser.UiBrowser
import org.scalajs.dom

object Client:
  def main(args: Array[String]): Unit =
    val http  = ClientBuilder.newBuilder.register(JsonMapperFeature(JsonMapper.permitAll)).build()
    val tasks = http.target("/api").calls[TasksApi]
    UiBrowser.render(dom.document.getElementById("app"))(new TaskList(tasks))
```

`public/index.html` mounts the ES module linked by Scala.js into `public/js`:

```html src=quickstart/public/index.html
<!doctype html>
<html lang="en">
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Scala EE quickstart</title>
<style>
  body { max-width: 32rem; margin: 3rem auto; padding: 0 1rem; font: 1rem/1.5 system-ui, sans-serif; }
  input { padding: .4rem .6rem; font: inherit; width: 60%; }
  button { padding: .4rem .9rem; font: inherit; }
  form p { min-height: 1.5rem; margin: .4rem 0 0; color: #b3261e; }
</style>
<div id="app"></div>
<script type="module" src="/js/main.js"></script>
</html>
```

## 5. Run it

```sh
sbt "client/fastLinkJS; server/run"
```

Open [http://localhost:8080/](http://localhost:8080/). Add a task and reload the page — it persists in the server's
`TaskStore`. Submit an empty field and the form immediately displays *must not be blank* without issuing a network
request.

## 6. Test it

Integration tests invoke the exact same `TasksApi` contract the browser calls, running the assembled CDI deployment in
memory with zero sockets. A single test-scoped producer disables HTTP port binding. The file is
`server/src/test/scala/quickstart/TasksSuite.scala`:

```scala src=quickstart/server/src/test/scala/quickstart/TasksSuite.scala#test
package quickstart

import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}
import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.rs.BadRequestException
import com.anjunar.scalaee.rs.cdi.RestCdi
import com.anjunar.scalaee.rs.client.DeferredCalls
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.rs.testkit.RestTestKit
import com.anjunar.scalaee.servlet.cdi.ServerStartup

import scala.concurrent.Await
import scala.concurrent.duration.*

/** In tests no server starts: the application is called in the same process. */
@Singleton
class NoServer:
  @Produces
  def startup: ServerStartup = ServerStartup.Disabled

class TasksSuite extends munit.FunSuite:

  /** The contract, called as the browser calls it, against the application CDI assembled. */
  private def withTasks[T](body: DeferredCalls[TasksApi] => T): T =
    val container = SeContainerInitializer().initialize()
    try
      val rest   = RestCdi(container)
      val server = RestTestKit.serve(rest.application, rest.turns)
      val client = server.clientBuilder.register(JsonMapperFeature(JsonMapper.permitAll)).build()
      body(client.target(server.baseUri.toString).calls[TasksApi])
    finally container.close()

  test("a task that was added is listed"):
    withTasks { tasks =>
      val task = new Task
      task.title.set("Test the contract")
      Await.result(tasks(_.add(task)), 5.seconds)
      val listed = Await.result(tasks(_.list()), 5.seconds)
      assertEquals(listed.map(_.title.get), Seq("Test the contract"))
    }

  test("a blank title is refused"):
    withTasks { tasks =>
      intercept[BadRequestException](Await.result(tasks(_.add(new Task)), 5.seconds))
    }
```

```sh
sbt server/test
```

## What you have built

- **One model (`Task`)** — validated and serialized on the server, bound directly to reactive form controls in the
  browser.
- **One contract (`TasksApi`)** — implemented by the resource, invoked by both the browser client and the test suite,
  checked by the compiler on every refactor.
- **Zero manual wiring** — CDI, Servlet, and JAX-RS discovered the store, resource, and JSON feature from build-time
  TASTy descriptors and validated the graph before startup.

Continue to [the family](family.md) to survey all thirteen libraries, or jump into the [tutorial](../tutorial/index.md) to
build a production-shaped blog with PostgreSQL, accounts, rich text, and server-side rendering.

<!-- pages: written by docsSync -->

---

[← Scala EE](../index.md) · [Contents](../SUMMARY.md) · [The family →](family.md)
