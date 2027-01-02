# Scala EE Remote

A page can live on the server. Its components, its handlers and its data are there, next to the database, and the browser
shows the page and tells what its user does. The application is one project for the JVM: no Scala.js, no REST interface for
its own pages, no JSON.

The first answer is ordinary HTML, which can be read without JavaScript. Then the browser connects over a WebSocket and
takes over the markup that is there.

> [!NOTE]
> [Scala EE Remote](https://github.com/anjunar/scala-ee-remote) is a library of its own: a later version may still
> change what an application calls. This page describes 2.1.0, which builds on Scala EE UI 2.1.0. It is another design than 0.9.0:
> an application of 0.9 does not run with it unchanged. [Coming from 0.9](#coming-from-09) says what is called otherwise now and
> what is not there.

The examples are from one application, a list of tasks in a database:
[`examples/ui-remote`](https://github.com/anjunar/scala-ee-docs/tree/master/examples/ui-remote) has it in full.

## What it is for

The components, the [router](router.md) and the [forms](forms.md) are the ones of a page in the browser. What differs is where
they run:

| | In the browser | Remote |
|---|---|---|
| The page's code runs | in the browser, compiled by Scala.js | on the server |
| It gets its data | through a REST contract | from the database, in the handler |
| The browser loads | your program | one ready-made program of 15 KB, with gzip |
| Each click | is answered at once | goes to the server and back |
| A page costs the server | nothing | memory and a connection, while somebody uses it |
| Without a connection | goes on, as far as you write it | what is typed stays, the rest waits until it is back |

It fits what is used signed in and online: an administration, a tool for a team, long lists and many forms. A page
[for everybody](#pages-for-everybody) can live there too, since the server has it only while its reader does something. What has
to work offline, or follows a pointer while it moves, belongs into the browser. Both can stand in one application.

## The build

```sbt src=ui-remote/build.sbt#build
/** The whole application: the model, the pages and the server. The browser gets nothing of it but what the pages show. */
lazy val tasks = project
  .in(file("."))
  .enablePlugins(ScalaEeCdiPlugin, ScalaEeOrmPlugin, ScalaEeDevPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    cdiApplication  := true,
    libraryDependencies ++= Seq(
      "com.anjunar"   %% "scala-ee-remote"              % remote,
      "com.anjunar"   %% "scala-ee-remote-forms"        % remote,  // what is typed in a form outlives a restart
      "com.anjunar"   %% "scala-ee-websocket"           % scalaEe, // the connection of a page
      "com.anjunar"   %% "scala-ee-servlet-cdi"         % "2.0.0", // the server, started by CDI
      "com.anjunar"   %% "scala-ee-ui-browser-router"   % ui,
      "com.anjunar"   %% "scala-ee-ui-browser-forms"    % ui,
      "com.anjunar"   %% "scala-ee-ui-browser-controls" % ui,      // the table
      "com.anjunar"   %% "scala-ee-ui-browser-charts"   % ui,      // the chart
      "com.anjunar"   %% "scala-ee-orm-sqlite-jdbc"     % scalaEe,
      "com.anjunar"   %% "scala-ee-orm-ddl"             % scalaEe,
      "com.anjunar"   %% "scala-ee-orm-json-mapper"     % scalaEe, // forms over entities
      "com.anjunar"   %% "scala-ee-validation-property" % scalaEe,
      "com.anjunar"   %% "scala-ee-remote-testkit"      % remote  % Test,
      "org.scalameta" %% "munit"                        % "1.2.0" % Test
    ),
    // SQLite is a native library, which Java asks to be allowed.
    run / fork         := true,
    run / javaOptions  += "--enable-native-access=ALL-UNNAMED",
    Test / fork        := true,
    Test / javaOptions += "--enable-native-access=ALL-UNNAMED",
    // `sbt dev` reloads the browser for these too.
    devFiles += (ThisBuild / baseDirectory).value.toGlob / "public" / "files" / "*.css"
  )
```

`scala-ee-remote` is enough for pages. An application must not have `scala-ee-ui-remote` 1.2.0 beside it, whose classes have the
same names. The server is [Servlet](../servlet/index.md), started by [CDI](../cdi/index.md), and `sbt dev` is a plug-in:

```sbt src=ui-remote/project/plugins.sbt#plugins
// `sbt dev`: starts the server, and shows a change in the browser some seconds after it was saved.
addSbtPlugin("com.anjunar" % "sbt-scala-ee-dev" % "2.0.0")
```

## The document

A page is a whole document, with its head. The server renders one for the first answer, and then each browser window has one of
its own, for as long as somebody uses it. Around every page stand the router and the links:

```scala src=ui-remote/src/main/scala/com/example/tasks/Office.scala#office
/** The document around every page. The server renders one for the first answer, and each browser window has one of its own
  * that lives, for as long as somebody uses it.
  */
final class Office(url: String, tasks: Tasks, environment: UiEnvironment) extends Html:
  private val router = new Router(Pages.routes(new TaskPages(tasks)), url, Pages.config)(using environment.executionContext)
  private val top    = new DocumentHead

  /** The status of the first answer: 404 for an address without a page. */
  def status: Int = router.responseStatus.get

  override def compose(): Unit =
    DocumentHead.provide(top)(using this)
    Router.provide(router)(using this)
    top.bind(
      HeadEntry.charset(),
      HeadEntry.meta("viewport", "width=device-width, initial-scale=1"),
      HeadEntry.title("Tasks"),
      HeadEntry.styleSheet("/files/tasks.css"),
      HeadEntry.styleSheet("/files/chart.css"),
      RemoteClient.script(s"/${RemoteClient.fileName}", socket = "/ui") // the program that shows the page, and where it connects
    )(using this)
    render(this) {
      lang = "en"
      head {}
      body {
        header {
          routerLink(Pages(_.tasks)) { text("Tasks") {} }
          routerLink(Pages(_.table)) { text("All of them") {} }
          routerLink(Pages(_.progress)) { text("Progress") {} }
        }
        main { child(router) {} }
      }
    }
```

`RemoteClient.script` is the line that makes it live: it names the program that shows the page, and the address where it connects.
Without that line a page is only read.

## The server

`RemoteUi` has the pages that are open. Its argument makes the document that a browser asks for, and the first answer is the same
document as text:

```scala src=ui-remote/src/main/scala/com/example/tasks/Server.scala#pages
/** The pages that are open, and the first answer of each. */
@Singleton
class OpenPages(tasks: Tasks):
  val ui: RemoteUi = OpenPages.of(tasks, EncryptedStates.in(Path.of("data", "remote.key"))) // the first start makes the file

  /** The page at `url` as HTML, with its status. */
  def first(url: String): (Int, String) =
    val environment = UiServer.environment()
    val page        = new Office(url, tasks, environment)
    val html        = UiServer.renderToStringAsync(environment)(page)(using environment.executionContext)
    val document    = "<!doctype html>" + Await.result(html, 10.seconds)
    (page.status, document)

  /** Before the server stops: each page gives its browser what the next one needs. */
  def stop(@Observes @Priority(-1) event: Shutdown): Unit = ui.close()

object OpenPages:
  /** Pages that live on this server. What is typed and not saved is kept by the browser, closed with `states`. */
  def of(tasks: Tasks, states: RemoteStates): RemoteUi =
    new RemoteUi(
      visit => new Office(visit.url, tasks, visit.environment),
      RemoteSettings.default.withStates(new RemoteForms(states, forms))
    )

  /** Writes what is in a form and not saved yet: everything of an entity, its id and its version too. */
  private val forms: JsonMapper = OrmJson.configureClient(JsonMapper.builder.access(AccessControl.permitAll)).build()
```

Two things belong into the deployment: the endpoint where a browser is connected to its page, and a servlet that sends the
documents and the program.

```scala src=ui-remote/src/main/scala/com/example/tasks/Server.scala#deployment
/** Where a browser is connected to its page. */
@ServerEndpoint("/ui")
class UiEndpoint(pages: OpenPages) extends RemoteEndpoint(pages.ui)

/** Every address without a servlet of its own: the program that shows the pages, or a page. */
@WebServlet(urlPatterns = Array("/"))
class Documents(pages: OpenPages) extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    if request.servletPath == s"/${RemoteClient.fileName}" then
      response.contentType = "text/javascript; charset=utf-8"
      response.setHeader("Cache-Control", "public, max-age=31536000, immutable") // its name changes with the program
      response.writer.write(RemoteClient.source)
    else
      val (status, document) = pages.first(request.requestURI + request.queryString.fold("")("?" + _))
      response.status = status
      response.contentType = "text/html; charset=utf-8"
      response.setHeader("Cache-Control", "no-store")
      response.setHeader("Content-Security-Policy", Documents.Policy)
      response.writer.write(document)

object Documents:
  /** Programs and styles come from files of this server alone. Tables and charts place their parts by `style` attributes. */
  private val Policy =
    "default-src 'none'; script-src 'self'; style-src 'self'; style-src-attr 'unsafe-inline'; connect-src 'self'; img-src 'self'; base-uri 'none'"

/** The files in `public/files/`, by the server itself. */
@WebServlet(urlPatterns = Array("/files/*"))
class Files extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    request.servletContext.getNamedDispatcher("default").get.forward(request, response)

/** Adds the endpoint to the server, which CDI starts. */
@Singleton
class Deployment:
  @Produces
  def connections: DeploymentCustomizer = info =>
    info.setResourceManager(ResourceManager.directory("public"))
    val _ = WebSocketDeploymentInfo().addEndpoint(Reflection.of[UiEndpoint]).install(info)
```

* **The program comes from the library's JAR**, `RemoteClient.source`. Its name changes with its content, so a browser may keep it.
* **The status is the application's to send**: 404 for an address without a page. With `renderErrorsOnServer = true` in the
  [router's settings](router.md#errors) a page whose data is not there has its status too.
* **`ui.close()` comes before the server stops.** Then a restart loses nothing that was typed.

This application has no login, so any browser gets a page. [Signing in](#signing-in-and-cdi) is a few lines more.

## The pages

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

  @At("/progress")
  def progress: Page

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
  def progress: Page       = Future(new Progress(service, service.groups))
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
      later:
        tasks.add(fresh.value.get)
        fresh.setModel(new Task)
        fresh.resetInteractionState()
  }
}
```

Every task in the list has a box to tick, with a handler of one line:

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskList.scala#tick
on("change") { _ => later(tasks.tick(task.get.id.get, done.value.get)) }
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

**`later` is for what waits.** It is `RemoteUi.later`, imported by its name. A handler is a batch of changes, in which nothing should wait and the ORM refuses to load.
What is inside `later` runs right after the handler, when the browser has been told what the handler changed, and may
wait. The page's next events wait for it; no other page does.

**A handler is the server's interface now.** Check in it what the user may do, as a REST resource would: a page stays open for
long. A validated form checks the model's constraints on the server; the attribute `required` is checked by the browser only.

## A page that hears of changes

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskList.scala#live
// Whoever changes a task, in this window or another one: this page reads them again, on its own thread.
own(tasks.onChange(() => later(shown.set(tasks.all))(using this)))
```

`later` may be called from any thread, by whoever has news for a page. What one user adds, the others see. A `Property`
belongs to one page: what several pages show together, each of them reads for itself. With a
[live query](../orm/index.md#live-queries) of the ORM the database itself tells of the change.

## A chart of live data

A [chart](charts.md) is a component like any other, so it lives on the server too, and the same line makes it follow:

```scala src=ui-remote/src/main/scala/com/example/tasks/Progress.scala#chart
final case class Group(state: String, tasks: Int)

/** How far everybody is: whoever adds or ticks a task, in whatever window, moves the bars of this one. */
final class Progress(tasks: Tasks, found: Seq[Group]) extends ElementComponent:
  val tagName = "section"

  private val groups = Property(found)

  override def compose(): Unit =
    own(tasks.onChange(() => later(groups.set(tasks.groups))(using this)))

    render(this) {
      heading(1) { text("How far are we?") {} }
      cartesianChart(groups) {
        caption = "Tasks by state"
        legendPosition = LegendPosition.Hidden
        xAxis(_.state) {}
        barSeries("Tasks", _.tasks) {}
      }
    }
```

Somebody ticks a task in another window, this page counts again, and its two bars move. Of a changed bar the browser gets one message
of some 150 bytes. The pointer over the chart, its tooltips and a window that changes its size send nothing at all: that is the chart's style sheet,
which the document names beside its own.

## A form over an entity

A page may keep a session of the ORM for as long as it is open, and bind a form to the entity itself:

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskEditor.scala#save
/** Back to the list, unless somebody else changed the task since this page read it. */
def finish(change: => Unit): Unit = later:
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

Scrolling, sorting, selecting, [editing](table-editing.md), dragging a column and `scrollTo` work as in the browser. Of a table over
100,000 rows the page has a few dozen, and takes [640 KiB](#settings-and-cost) of the server's memory.

## What a page can rely on

* **It is alone.** Its handlers run one after the other, on a thread of its own that may wait.
* **An interruption loses nothing.** The browser connects again by itself. What the user typed meanwhile is there, and nothing is
  done twice. A page waits 30 seconds for its browser.
* **It comes back.** After a restart of the server, a new release, a reload, or a time in which nobody used it, the page is made
  again at its address, with what the user had entered and not saved. Passwords, codes and card data are never kept.
* **It ends** with the window and with the login.

What was entered is kept by the browser, encrypted, for the same user and a day. `withStates` in the example switches that on:
`EncryptedStates.in` names the file with the key, and `RemoteForms` adds the forms over models, written by the application's JSON
mapper. If somebody else has saved the record in the meantime, the form shows theirs and offers what was entered.

What has no form gets a name. `remembered("tasks.search", "")` is a `Property` like any other, whose value is there again. A
control outside a form over a model needs a `name` that is unique in the page. Everything else begins anew, such as an open menu.

## Pages for everybody

A document that is only read costs the server no more than its HTML, if it says that its page can wait for its user. The third
argument of `RemoteClient.script` says when the page is made:

| `Waking` | The page is made |
|---|---|
| `AtOnce`, the default | when the document is there |
| `OnSign` | with the first movement of the pointer, touch or key |
| `OnTouch` | when its user clicks, enters or scrolls something in it |

`ui.waking(isSignedIn = …)` chooses: at once for who is signed in, with the first sign for everybody else, and later still when many
pages are open. The first click counts, the page gets it as soon as it is there. Links work without a page.

**A page that nobody uses is parked.** The browser goes on showing it, the server has it no more, and with the next movement it is
made again. By default that is after 30 minutes without anything done, or 5 without being seen, for who is signed in, and after 5
and 1 for everybody else. `withParking` sets other times, and `RemoteUi.keepOpen()` in a component keeps its page running.

For the style sheet the document's root has `data-ui-remote`: `connecting`, `connected`, `lost`, `parked`, `busy` when the server
had no room for a page, and `over` when a browser told more than it may.

## Signing in and CDI

`@ServerEndpoint(value = "/ui", configurator = classOf[RemoteHandshake])` ties each page to the browser's HTTP session and to the
user who is signed in: `visit.caller` is a `RemoteCaller` with both. The page ends when the session does, by a sign-out in any
window, by its time, or because somebody else signs in, and its browser loads the document again. While the user does something,
the session stays alive. `ui.end(…)` ends the pages of the callers you choose, such as of a user who is locked out.

With `scala-ee-remote-cdi` a component [injects](cdi.md) as elsewhere, `inject[Tasks]`: `withScope(new RemoteCdi(container))` in the
settings, and `RemoteCdiHandshake` as the configurator. Request-scoped beans live as long as the page, session-scoped ones are
those of the browser's session. The library's
[sample](https://github.com/anjunar/scala-ee-remote/tree/v2.0.1/sample) is an application with a sign-in and all of this.

## Files, and what runs in the browser

* **Files** go over HTTP beside the page, through the servlet `RemoteFiles` below the path that `withFiles` names.
  `RemoteFiles.download(name, type)(out => …)` in a handler gives the user a file, and the field `fileUpload(file => …)` takes one, with
  its progress. A file may have 10 MB unless `maxSize` says otherwise.
* **An island** is an element that a program in the browser fills: a map, a drawing that follows the hand. `island("sales-map", HeadEntry.module("/maps.js"))`
  gives it properties and hears its events; `islandInput` is one with a value, as a field of a form. Any custom element will do.
* **The editor [Ember](ember.md)** has two islands from 3.8 on: the
  [editor for web pages](https://github.com/anjunar/scala-ee-ui-ember/blob/v4.0.0/docs/ISLAND.md) and the
  [small one for Markdown](https://github.com/anjunar/scala-ee-ui-ember/blob/v4.0.0/docs/MARKDOWN-ISLAND.md).

## What stays the browser's

When a handler on the server runs, the browser has long acted. So what it is to do with an event is
[declared where the handler is](events.md#keys-and-prevented-defaults): `on("submit", EventRule.prevent)`. `event.preventDefault()` inside
the handler comes too late.

What needs the browser's own objects is not there: `dom.window`, a canvas, the clipboard, [passkeys](webauthn.md). An island can have them.
It compiles all the same, because Scala EE UI knows the browser. A `var` in an `object`, harmless in a browser, belongs to all users
at once on a server. No check in the build finds either of them.

## Testing a page

`scala-ee-remote-testkit` uses a page as its user does, without a browser and in milliseconds:

```scala src=ui-remote/src/test/scala/com/example/tasks/TasksSuite.scala#test
test("what one window adds and ticks, the other shows"):
  running { open =>
    val (mine, theirs) = (open("/"), open("/"))
    mine.field("Title").enter("Water the plants")
    mine.button("Add").click()
    mine.await(titles(mine) == Seq("Water the plants"))
    theirs.await(titles(theirs) == Seq("Water the plants"))
    theirs.field("Done").click()
    mine.await(mine.field("Done").isChecked)
  }
```

`TestPage(ui, address)` is a page without a server, as in the example. `new TestBrowser(address)` asks a running application for its
documents, with its sign-in and its session. `remake()` is a restart of the server, `reload()` a reload, `lose()` and `comeBack()` an
interruption, and `leaveAlone()` a user who goes away until `wake()`. The test kit has no layout and no style sheets: how a page looks
is for a few tests in browsers.

## Settings and cost

`RemoteSettings.default` has a method for each, `withKeepFor(1.minute)`:

| Setting | Default | |
|---|---|---|
| `keepFor` | 30 seconds | how long a page waits for its browser |
| `parking` | by the caller | after how long a page that nobody uses is parked |
| `maxPages` | 10,000 | pages at once; a browser beyond that shows the first answer and asks again |
| `loadFor` | 5 seconds | how long a new page may load before it is shown as it is by then |
| `states` | none | what keeps the entries that are not saved |
| `files` | none | the path of the servlet for files |
| `scope` | none | what surrounds a page, such as the contexts of CDI |
| `longestText`, `mostText` | 4 and 64 million characters | how much long text a page may have in its fields, and all pages together |

Measured on 23 December 2026 on JDK 25, with 200 pages over real connections, as what the heap holds after a full collection:

| A page | Memory of the server |
|---|---|
| with a sign-in, CDI, a list and a field | 100 KiB |
| with a table over 100,000 rows | 640 KiB, and 950 KiB after a jump into its middle |
| that is parked | nothing |

The connection is 50 KiB of it. Choose `maxPages` by the memory you have: a thousand such tables, used at the same moment, are up to a
gigabyte. There is no limit yet for the pages of one user.

Several servers need no shared state, only the same key in `EncryptedStates`. A connection has to come back to its server only within
the 30 seconds; otherwise it finds a new page.

## Coming from 0.9

The components, the router and the forms stay as they are. What is around them is called otherwise:

| 0.9 | 0.10 |
|---|---|
| the package `com.anjunar.scalaee.remote` | `com.anjunar.scalaee.ui.remote` |
| `Remote.install(deployment, settings)(page => …)` | a `RemoteUi`, a `RemoteEndpoint` and a servlet for the documents, [as above](#the-server) |
| a component for the page's content | a whole document, with its head and its `RemoteClient.script` |
| `Remote.later` | `RemoteUi.later` |
| `RemoteSettings().setGrace(…)` | `RemoteSettings.default.withKeepFor(…)` |
| `setSecretFile`, `setFormMapper` | `withStates(new RemoteForms(EncryptedStates.in(file), mapper))` |
| `setScopes(RemoteCdi(container))` | `withScope(new RemoteCdi(container))` |
| `scala-ee-remote-ember` | [Ember's own islands](#files-and-what-runs-in-the-browser) |
| `page.resume()` in a test | `page.remake()` |

Not there are `remoteView` for a page within a page of the browser's own, the sbt plug-in with `remoteCheck`, limits for the nodes of a
page and for the pages of a session, and the template. Nobody has tried a native image yet.

The [README](https://github.com/anjunar/scala-ee-remote/blob/v2.0.1/README.md) has the details, and the
[architecture](https://github.com/anjunar/scala-ee-remote/blob/v2.0.1/docs/ARCHITECTURE.md) the reasons.

<!-- pages: written by docsSync -->

---

[← Calling the server](server-calls.md) · [Contents](../../SUMMARY.md) · [CDI in the tree →](cdi.md)
