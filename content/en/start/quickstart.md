# Quickstart

From an empty directory to a REST endpoint with a page that calls it: a list of tasks, kept by a server on the JVM and
shown in the browser, with one model and one contract for both sides. It takes about fifteen minutes.

## What you need

- JDK 25 and sbt 2.1.2. Scala 3.9.0 and Scala.js 1.23.0 come with the build.
- A browser.

The finished project is `examples/quickstart` in this site's repository. Every block of code on this page is a part of
it, and it is compiled and tested with every build of the site.

> [!NOTE]
> The page describes the 1.1 line, which is not on Maven Central yet: until it is, its artifacts come from the local
> Ivy repository, where each member's repository publishes them from its sources.

## 1. The build

Three files make the build. `project/build.properties` names sbt:

```text title=project/build.properties
sbt.version=2.1.2
```

`project/plugins.sbt` adds Scala.js and two plug-ins of the family. Reflection's describes your classes at build time;
CDI's validates the deployment before the server runs.

```sbt src=quickstart/project/plugins.sbt#plugins
addSbtPlugin("org.scala-js" % "sbt-scalajs"             % "1.23.0")
addSbtPlugin("com.anjunar"  % "sbt-scala-ee-reflection" % "1.1.0-SNAPSHOT")
addSbtPlugin("com.anjunar"  % "sbt-scala-ee-cdi"        % "1.1.0-SNAPSHOT")
```

`build.sbt` has three modules: `shared` is compiled for the JVM and for Scala.js, `server` is the JVM's program,
`client` the browser's.

```sbt src=quickstart/build.sbt#build
import org.scalajs.linker.interface.ModuleKind

val scala3  = "3.9.0"
val scalaEe = "1.1.0-SNAPSHOT"

ThisBuild / scalaVersion := scala3
ThisBuild / organization := "example"
// While 1.1 is a snapshot: one release of Reflection on every class path.
ThisBuild / dependencyOverrides ++= Seq(ee("scala-ee-reflection-api"), ee("scala-ee-reflection-runtime"))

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

`reflectionScope := ReflectionScope.Annotated` tells Reflection to describe the classes that carry an annotation of the
family, and what their signatures reach, instead of every class.

## 2. The model and the contract

A task has a title and a mark for done. Its fields are properties, not plain `var`s: a form can bind to them, and the
JSON mapper and Validation read them. The constraints are annotations of Scala EE Validation.

```scala src=quickstart/shared/src/main/scala/quickstart/Task.scala#task
/** Something to do. Its state lives in properties, which a form binds to and the JSON mapper reads and writes. */
@reflect
class Task:

  @NotBlank
  @Size(max = 80)
  val title = Property("")

  val done = Property(false)
```

The REST contract is a trait with JAX-RS's annotations. It is the only place where the paths, the HTTP methods and the
media types are written.

```scala src=quickstart/shared/src/main/scala/quickstart/TasksApi.scala#contract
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

Both files are in `shared/src/main/scala/quickstart`, so the server and the browser compile the same source.

## 3. The server

The resource class implements the contract. CDI creates one for each request and passes it the store, a bean that
lives as long as the application.

```scala src=quickstart/server/src/main/scala/quickstart/TasksResource.scala#store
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

The rest of the server is four small declarations in `Server.scala`. The application's path:

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#application
/** The REST application: every resource under `/api`. */
@ApplicationPath("api")
class Api extends Application
```

JSON, through the family's mapper, which validates every object it reads:

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#json
/** Objects travel as JSON. The mapper validates what it reads against the model's constraints. */
@Provider
class Json extends Feature:

  private val mapper =
    val builder = JsonMapper.builder.access(AccessControl.permitAll)
    builder.validation(ValidatorFactory.builder.forMapper(builder).build()).build()

  override def configure(context: FeatureContext): Boolean = JsonMapperFeature(mapper).configure(context)
```

The directory with the browser's files:

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#files
/** The browser's files: `public/` beside the build, `index.html` at `/`. */
@Singleton
class Web:
  @Produces
  def files: DeploymentCustomizer =
    _.setResourceManager(ResourceManager.directory("public")).setWelcomePages("index.html")
```

And the program. Starting CDI starts everything else: it finds the beans, the resource and the providers, and Servlet's
CDI module starts the HTTP server on port 8080.

```scala src=quickstart/server/src/main/scala/quickstart/Server.scala#main
object Server:
  def main(args: Array[String]): Unit =
    SeContainerInitializer().initialize()
    println("Tasks on http://localhost:8080/")
```

Start it, and ask it for the tasks:

```sh
sbt server/run
curl -i -X POST -H "Content-Type: application/json" -d '{"title":"Write the docs"}' http://localhost:8080/api/tasks
curl http://localhost:8080/api/tasks
```

```json
[{"title":"Write the docs","done":false}]
```

A task without a title is refused with status 400 and a problem document (RFC 9457) that names the member and the
constraint (shown here on several lines):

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
> Before the server starts, the build prints the result of `cdiValidate`, the check of the whole deployment. Its
> warning C301 about `@Path` on the trait `TasksApi` can be ignored: CDI says that it does not read annotations on
> traits, and JAX-RS, which does, is the one that needs this one.

## 4. The page

The page is one component of Scala EE UI. It keeps the tasks it shows in a `ListProperty`, and has a form over a draft
task. `input(_.title)` binds a text field to the draft's property and checks the property's constraints as the reader
types, the same `@NotBlank` and `@Size` the server checks.

```scala src=quickstart/client/src/main/scala/quickstart/TaskList.scala#component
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

`tasks(_.list())` and `tasks(_.add(task))` are calls of the contract: the client reads the trait's annotations, sends
the request, and gives the answer as a `Future`. The program builds the client and mounts the component:

```scala src=quickstart/client/src/main/scala/quickstart/Client.scala#client
object Client:
  def main(args: Array[String]): Unit =
    val http  = ClientBuilder.newBuilder.register(JsonMapperFeature(JsonMapper.permitAll)).build()
    val tasks = http.target("/api").calls[TasksApi]
    UiBrowser.render(dom.document.getElementById("app"))(new TaskList(tasks))
```

`public/index.html` is the document the server sends. It loads the module that Scala.js links into `public/js`.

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

Open [http://localhost:8080/](http://localhost:8080/). Add a task: it appears in the list, and it is still there after a
reload, because the server keeps it. Press *Add* with an empty field: the form shows *must not be blank* and sends
nothing.

## 6. Test it

A test calls the application through the same contract the browser uses, in one process and without a socket. A bean
of the test sources turns the server's start off.

```scala src=quickstart/server/src/test/scala/quickstart/TasksSuite.scala#test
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

- A model, `Task`, written once: the server validates it and writes it as JSON, the browser binds a form to it.
- A contract, `TasksApi`, written once: implemented by the server, called by the browser and by the test.
- A server whose parts found each other: no registration code names the resource, the provider or the store.

From here, [the family](family.md) introduces every member, and the [tutorial](../tutorial/index.md) builds a complete
application: a database, accounts, an editor, pages rendered on the server.

<!-- pages: written by docsSync -->

---

[← Scala EE](../index.md) · [Contents](../SUMMARY.md) · [The family →](family.md)
