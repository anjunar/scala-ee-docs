# Scala EE Remote

A page can live on the server. Its components, its handlers and its data are there, next to the database, and the browser
shows the page and tells what its user does. The application is one project for the JVM: no Scala.js, no REST interface for
its own pages, no JSON.

> [!NOTE]
> [Scala EE Remote](https://github.com/anjunar/scala-ee-remote) is a library of its own, and a preview: a later version may still
> change what an application calls. This page describes 0.9.0, which builds on Scala EE UI 1.2 and stays with it. 0.10 is another
> design, on Scala EE UI 1.4: an application of 0.9 does not run with it unchanged, and it has no `scala-ee-remote-ember` and no
> `remoteCheck` yet. [Its README](https://github.com/anjunar/scala-ee-remote#readme) describes it.

The examples are from one application, a list of tasks in a database:
[`examples/ui-remote`](https://github.com/anjunar/scala-ee-docs/tree/master/examples/ui-remote) has it in full.

## What it is for

The components, the [router](router.md) and the [forms](forms.md) are the ones of a page in the browser. What differs is where
they run:

| | In the browser | Remote |
|---|---|---|
| The page's code runs | in the browser, compiled by Scala.js | on the server |
| It gets its data | through a REST contract | from the database, in the handler |
| The browser loads | your program | one ready-made program of 33 KB |
| Each click | is answered at once | goes to the server and back |
| An open page costs the server | nothing | memory, and a connection |
| Without a connection | goes on, as far as you write it | what is typed stays, the rest waits until it is back |

It fits what is used signed in and online: an administration, a tool for a team, long lists and many forms. A public site with
many readers, or a page that has to work offline, belongs into the browser. Both can stand in one application.

## The build

```sbt src=ui-remote/build.sbt#build
/** The whole application: the model, the pages and the server. The browser gets nothing of it but what the pages show. */
lazy val tasks = project
  .in(file("."))
  .enablePlugins(ScalaEeCdiPlugin, ScalaEeOrmPlugin, ScalaEeDevPlugin, ScalaEeRemotePlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    cdiApplication  := true,
    libraryDependencies ++= Seq(
      "com.anjunar"   %% "scala-ee-remote"              % remote,
      "com.anjunar"   %% "scala-ee-servlet-cdi"         % "1.1.2", // the server, started by CDI
      "com.anjunar"   %% "scala-ee-ui-browser-router"   % ui,
      "com.anjunar"   %% "scala-ee-ui-browser-forms"    % ui,
      "com.anjunar"   %% "scala-ee-ui-browser-controls" % ui,      // the table
      "com.anjunar"   %% "scala-ee-orm-sqlite-jdbc"     % scalaEe,
      "com.anjunar"   %% "scala-ee-orm-ddl"             % scalaEe,
      "com.anjunar"   %% "scala-ee-orm-json-mapper"     % scalaEe, // forms over entities outlive a restart
      "com.anjunar"   %% "scala-ee-validation-property" % scalaEe,
      "com.anjunar"   %% "scala-ee-remote-testkit"      % remote  % Test,
      "org.scalameta" %% "munit"                        % "1.2.0" % Test
    ),
    // SQLite is a native library, which Java asks to be allowed.
    run / fork         := true,
    run / javaOptions  += "--enable-native-access=ALL-UNNAMED",
    Test / fork        := true,
    Test / javaOptions += "--enable-native-access=ALL-UNNAMED",
    // `sbt dev` reloads the browser for these too, and shows what cannot run on a server over the page.
    devFiles += (ThisBuild / baseDirectory).value.toGlob / "public" / "files" / "*.css",
    devCheck := remoteCheck.value
  )
```

The server is [Servlet](../servlet/index.md), started by [CDI](../cdi/index.md). Two sbt plug-ins belong to it:

```sbt src=ui-remote/project/plugins.sbt#plugins
// `sbt dev`: starts the server, and shows a change in the browser some seconds after it was saved.
addSbtPlugin("com.anjunar" % "sbt-scala-ee-dev" % "1.2.0")
// `sbt remoteCheck`: finds what compiles and cannot run on a server.
addSbtPlugin("com.anjunar" % "sbt-scala-ee-remote" % "0.9.0")
```

## Installing it

`Remote.install` adds the pages to a servlet deployment: the document, the program that shows the pages, and the WebSocket. Its
last argument makes the component of a page that a browser opens.

```scala src=ui-remote/src/main/scala/com/example/tasks/Server.scala#deployment
/** Adds the pages to the server, which CDI starts. */
@Singleton
class Deployment(tasks: Tasks):
  @Produces
  def pages: DeploymentCustomizer = info =>
    val settings = RemoteSettings()
      .setTitle("Tasks")
      .addStyles("/files/tasks.css")
      .setAnonymous(true)                                       // this application has no login
      .setSecretFile(Path.of("data", "remote.key"))             // what is typed outlives a restart; the first start makes the file
      .setFormMapper(Deployment.forms)
    val _ = Remote.install(info.setResourceManager(ResourceManager.directory("public")), settings)(page => new Office(page, tasks))

object Deployment:
  /** Writes what is in a form and not saved yet: everything of an entity, its id and its version too. */
  val forms: JsonMapper = OrmJson.configureClient(JsonMapper.builder.access(AccessControl.permitAll)).build()

/** The files in `public/files/`, by the server itself. Every other address is a page. */
@WebServlet(urlPatterns = Array("/files/*"))
class Files extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    request.servletContext.getNamedDispatcher("default").get.forward(request, response)
```

By default a page opens only for somebody who is signed in, with whatever authenticates the deployment's requests;
`setAnonymous(true)` opens it for anybody. The document has a strict content security policy by itself, so scripts and styles
come from files of this server.

## The pages

Around every page stands one component with the router. Each browser window has one of its own, for as long as it is open:

```scala src=ui-remote/src/main/scala/com/example/tasks/Office.scala#office
/** What every page has around it. Each browser window has one of its own, for as long as it is open. */
final class Office(page: PageRequest, tasks: Tasks) extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    val router = new Router(Pages.routes(new TaskPages(tasks)), page.address, Pages.config)(using environment.executionContext)
    Router.provide(router)(using this)
    render(this) {
      header {
        routerLink(Pages(_.tasks)) { text("Tasks") {} }
        routerLink(Pages(_.table)) { text("All of them") {} }
      }
      main { child(router) {} }
    }
```

The pages are written as every other page. Here they are a [contract](router.md#pages-as-a-contract):

```scala src=ui-remote/src/main/scala/com/example/tasks/Pages.scala#pages
/** The pages and their addresses. A link is a call of its page, `routerLink(Pages(_.task(id)))`, so one to a page that is
  * not there does not compile.
  */
trait Pages:
  @At("/")
  def tasks: Page

  @At("/tasks/:id")
  def task(id: UUID): Page

  @At("/table")
  def table: Page

  @At("/not-found", status = 404)
  def notFound: Page
```

A page is made with what it shows. Loading it is a `Future`, on a thread of the application's own:

```scala src=ui-remote/src/main/scala/com/example/tasks/Pages.scala#loading
/** Each page with what it needs of the database, which is read on a thread of its own. */
final class TaskPages(service: Tasks) extends Pages:
  private given ExecutionContext = TaskPages.reading

  def tasks: Page          = Future(new TaskList(service, service.all))
  def task(id: UUID): Page = Future(new TaskEditor(service.open(id).getOrElse(throw new NoSuchElementException)))
  def table: Page          = Future.successful(new TaskTable(service))
  def notFound: Page       = Future.successful(new NotFound)

object TaskPages:
  val reading: ExecutionContext = ExecutionContext.fromExecutor(Executors.newVirtualThreadPerTaskExecutor())
```

## A handler works on the database

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskList.scala#add
form(new Task) { fresh ?=>
  val title = input(_.title) { placeholder = "A new task"; ariaLabel = "Title" }
  button("Add") { buttonType("submit") }
  Messages.of(title)

  on("submit", EventRule.prevent) { _ =>
    if fresh.validate() then
      Remote.later:
        tasks.add(fresh.value.get)
        fresh.setModel(new Task)
        fresh.resetInteractionState()
  }
}
```

Every task in the list has a box to tick, with a handler of one line:

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskList.scala#tick
on("change") { _ => Remote.later(tasks.tick(task.get.id.get, done.value.get)) }
```

`tasks` is a service of the application, a bean like any other. There is nothing between the page and it:

```scala src=ui-remote/src/main/scala/com/example/tasks/Tasks.scala#service
/** What the pages can do with tasks. Each call is a session of its own, whose changes are in the database when it returns. */
@Singleton
class Tasks(database: Database):
  private val listeners = ConcurrentHashMap.newKeySet[() => Unit]()

  /** What is still to do first, then in the order the tasks were made in. */
  def all: Seq[Task] = database.readOnlySession(Session.current.query[Task].orderBy(_.done.asc).orderBy(_.id.asc).list)

  def find(id: UUID): Option[Task] = database.session(Session.current.find[Task](id))

  def add(task: Task): Unit = changing(Session.current.save(task))

  def tick(id: UUID, done: Boolean): Unit = changing:
    Session.current.find[Task](id).foreach { task =>
      task.done.set(done)
      Session.current.save(task)
    }

  /** Calls `listener` after every change, wherever in the application that was, on the thread that made it. */
  def onChange(listener: () => Unit): Subscription =
    listeners.add(listener)
    Subscription.onClose { val _ = listeners.remove(listener) }

  private def changing(work: Session ?=> Unit): Unit =
    database.session(work)
    changed()

  private def changed(): Unit = listeners.forEach(_())
```

**`Remote.later` is for what waits.** A handler is a batch of changes, in which nothing should wait and the ORM refuses to load.
What is inside `Remote.later` runs right after the handler, when the browser has been told what the handler changed, and may
wait. The page's next events wait for it; no other page does.

**A handler is the server's interface now.** Check in it what the user may do, as a REST resource would: a page stays open for
long. A validated form checks the model's constraints on the server; the attribute `required` is checked by the browser only.

## A page that hears of changes

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskList.scala#live
// Whoever changes a task, in this window or another one: this page reads them again, on its own thread.
own(tasks.onChange(() => Remote.later(shown.set(tasks.all))(using this)))
```

`Remote.later` may be called from any thread, by whoever has news for a page. What one user adds, the others see. A `Property`
belongs to one page: what several pages show together, each of them reads for itself.

## A form over an entity

A page may keep a session of the ORM for as long as it is open, and bind a form to the entity itself:

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskEditor.scala#save
/** Back to the list, unless somebody else changed the task since this page read it. */
def finish(change: => Unit): Unit = Remote.later:
  try
    change
    Router.back(Pages(_.tasks).path)
  catch case _: StaleAggregate => problem.set("Somebody changed this task in the meantime. Please reload the page.")

button("Save") { buttonType("submit") }
button("Delete") {
  buttonType("button")
  onClick(_ => finish(editing.delete()))
}

on("submit", EventRule.prevent) { _ => if edited.validate() then finish(editing.save()) }
```

The entity knows the version it was loaded with. When somebody else has saved it since, `save` fails with `StaleAggregate`, and
the page says so. `Router.back` leads to the list as it was left, scrolled and searched.

## Long lists

[`tableView`](table.md), [`virtualList`](virtual-list.md) and [`dataGrid`](data-grid.md) make the rows that are seen and a screen
of them on either side, whether there are fifty or a hundred thousand. With a [remote list](remote-data.md) the page reads no
more than these from the database:

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskTable.scala#table
final case class Rows(from: Int, count: Int, sorting: Seq[RemoteSort] = Nil)

/** Every task there is, a hundred thousand as well as ten: the page has the rows that are seen and a few around them. */
final class TaskTable(tasks: Tasks) extends ElementComponent:
  val tagName = "section"

  private def read(rows: Rows): Future[RemotePage[Task, Rows]] = Future {
    val (found, total) = tasks.part(rows.from, rows.count, byTitle = rows.sorting.headOption.map(_.ascending))
    RemotePage(found, offset = Some(rows.from), totalCount = Some(total))
  }(using TaskPages.reading)                                        // not the page's thread, on which this would be a handler

  override def compose(): Unit =
    val rows = new RemoteListProperty[Task, Rows](
      RemoteLoader(read),
      Rows(from = 0, count = 50),
      executionContext = environment.executionContext,              // the page's thread, for what has been read
      sortUpdater = Some((rows, sorting) => rows.copy(sorting = sorting)),
      rangeQueryUpdater = Some((rows, from, count) => rows.copy(from = from, count = count))
    )
    render(this) {
      heading(1) { text("All tasks") {} }
      div {
        classes = "table"                                           // it has a height: without one the table would grow with its rows
        tableView(rows) {
          column[Task, String]("Title") { prefWidth = 380; sortable = true; sortKey = "title"; cellValueFactory = _.value.title }
          column[Task, Boolean]("Done") { prefWidth = 100; cellValueFactory = _.value.done }
        }
      }
    }
```

* The loader reads on a pool of the application's; the list gets the page's execution context.
* Give the table a height, of its own or of what is around it. Without one it grows with its rows.

Scrolling, sorting, selecting, [editing](table-editing.md), dragging a column and `scrollTo` work as in the browser. In a table over
100,000 rows of SQLite a jump into the middle takes about 60 ms on one machine, and the page 0.8 MB of the server's memory. Firefox
shows about 550,000 rows of the usual height in one table, since it makes no element higher; Chromium shows a million.

## What a page can rely on

* **It is alone.** Its handlers run one after the other, on a thread of its own that may wait.
* **An interruption loses nothing.** The browser connects again by itself. What the user typed meanwhile is there, with the
  cursor where it was, and nothing is done twice. A page waits a minute for its browser.
* **It comes back.** After a restart of the server, a new release, a reload, or five minutes in a hidden tab the page is built
  again at its address. What the user had entered in a form and not saved is there again, and passwords are not: they never
  leave the page.
* **It ends** with the window and with the login.

For the restart the browser keeps the entries, encrypted: `setSecretFile` names the key. Forms over entities need
`setFormMapper`. Everything else that should come back gets a name, `remembered("tasks.search", "")`, which is a `Property` like any
other. If somebody else has saved the record in the meantime, the form shows theirs and offers what was entered.

## Services, files, and what runs in the browser

* **CDI:** with `scala-ee-remote-cdi` and `setScopes(RemoteCdi(container))` a component [injects](cdi.md) as elsewhere, `inject[Tasks]`.
  Request-scoped beans live as long as the page, session-scoped ones are those of the browser's session.
* **Files:** `RemoteFiles.current.download(name, type, bytes)` gives the user a file, and `fileUpload(file => …)` takes one. Both go
  over HTTP beside the page.
* **Ember:** `scala-ee-remote-ember` has the [document editor](ember.md) as a field of a form, `emberInput(_.text)`. The editor runs in the
  browser, and the page has the document.
* **An island** is any other part that has to run in the browser, a map or a chart, with a program of the application's.

## What stays the browser's

When a handler on the server runs, the browser has long acted. So what it is to do with an event is
[declared where the handler is](events.md#keys-and-prevented-defaults): `on("submit", EventRule.prevent)`. `event.preventDefault()` inside
the handler comes too late.

What needs the browser's own objects is not there: `dom.window`, a canvas, the clipboard, [passkeys](webauthn.md). It compiles all the
same, because Scala EE UI knows the browser, and a `var` in an `object`, harmless in a browser, belongs to all users at once on
a server. `sbt remoteCheck` finds both in the build, and runs before `test`, `package` and `run`.

## Testing a page

`scala-ee-remote-testkit` uses a page as its user does, without a browser and in milliseconds:

```scala src=ui-remote/src/test/scala/com/example/tasks/TasksSuite.scala#test
test("what one window adds and ticks, the other shows"):
  running { open =>
    val (mine, theirs) = (open("/"), open("/"))
    mine.field("Title").enter("Water the plants")
    mine.button("Add").click()
    assertEquals(titles(mine), Seq("Water the plants"))
    theirs.await(titles(theirs) == Seq("Water the plants"))
    theirs.field("Done").check()
    mine.await(mine.field("Done").isChecked)
  }
```

`page.resume()` is a restart of the server. The test kit has no layout and no style sheets: how a page looks is for a few tests in
browsers.

## Settings and cost

| Setting | Default | |
|---|---|---|
| `setGrace` | 1 minute | how long a page waits for its browser |
| `setHiddenFor`, `setIdleFor` | 5 minutes, 30 minutes | how long a page runs in a hidden tab, and without anything done in it |
| `setMaxPagesPerSession`, `setMaxPages` | 20, 10,000 | pages at once |
| `setName`, `setPath` | `app`, `/` | several applications in one deployment |
| `setUser` | the request's user | who is signed in |
| `setLatency` | none | for development: as on a slow connection |

Measured in December 2026 on JDK 25 with a page on which people are searched, edited and saved: an open page takes 156 KB of memory.
With 5000 users at work at once the server used one and a half processors, and half of the answers were ready within 0.3 ms.

Several servers need no shared state, only the same secret and a proxy that keeps a browser with one of them.

The [README](https://github.com/anjunar/scala-ee-remote/blob/v0.9.0/README.md) of 0.9.0 has the details, and its
[architecture](https://github.com/anjunar/scala-ee-remote/blob/v0.9.0/docs/ARCHITECTURE.md) the reasons.

<!-- pages: written by docsSync -->

---

[← Calling the server](server-calls.md) · [Contents](../../SUMMARY.md) · [CDI in the tree →](cdi.md)
