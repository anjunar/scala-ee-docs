# UI Remote

A page can live on the server. Its components, its handlers and its data are there, next to the database, and the browser
shows the page and tells what its user does. The application is one project for the JVM: no Scala.js, no REST interface for
its own pages, no JSON.

> [!IMPORTANT]
> New in 1.2, which is not released yet. [What 1.2 brings](../../start/next.md#try-it-before-the-release) says how to try it.

The examples are from one application, a list of tasks in a database:
[`examples/ui-remote`](https://github.com/anjunar/scala-ee-docs/tree/master/examples/ui-remote) has it in full.

## What it is for

The components, the [router](router.md) and the [forms](forms.md) are the ones of a page in the browser. What differs is where
they run:

| | In the browser | UI Remote |
|---|---|---|
| The page's code runs | in the browser, compiled by Scala.js | on the server |
| It gets its data | through a REST contract | from the database, in the handler |
| The browser loads | your program | one ready-made program of 7 KB |
| Each click | is answered at once | goes to the server and back |
| An open page costs the server | nothing | memory, and a connection |
| Without a connection | goes on, as far as you write it | waits until it is back |

It fits what is used signed in and online, an administration, a tool for a team. A public site with many readers, a page that
draws or drags, or one that has to work offline belongs into the browser. Both can stand in one application, page by page of
the server's addresses.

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
      ee("scala-ee-ui-browser-forms"),
      ee("scala-ee-ui-browser-router"),
      ee("scala-ee-ui-remote"),
      ee("scala-ee-servlet-cdi"),
      ee("scala-ee-websocket"),
      ee("scala-ee-validation-property"),
      ee("scala-ee-orm-sqlite-jdbc"),
      ee("scala-ee-orm-ddl"),
      ee("scala-ee-orm-cdi")
    ),
    Compile / run / fork        := true,
    // SQLite is a native library, which Java asks to be allowed.
    Compile / run / javaOptions += "--enable-native-access=ALL-UNNAMED",
    devFiles += (ThisBuild / baseDirectory).value.toGlob / "public" / "*.css"
  )
```

`scala-ee-ui-remote` brings the pages' side and carries the browser's program; the server is
[Servlet](../servlet/index.md) with [WebSocket](../websocket/index.md).

## The pages

They are written as every other page. Here they are a [contract](router.md#pages-as-a-contract):

```scala src=ui-remote/src/main/scala/com/example/tasks/Pages.scala#pages
/** The pages and their addresses. A link is a call of its page, `routerLink(Pages(_.task(id)))`, so one to a page that is
  * not there does not compile.
  */
trait Pages:
  @At("/")
  def tasks: Page

  @At("/tasks/:id")
  def task(id: UUID): Page

  @At("/not-found", status = 404)
  def notFound: Page
```

A page is made with what it shows. Loading it is a `Future`, on a thread of the application's own:

```scala src=ui-remote/src/main/scala/com/example/tasks/Pages.scala#loading
/** Each page with what it needs of the database, which is read on a thread of its own. */
final class TaskPages(database: Database) extends Pages:
  import TaskPages.given

  def tasks: Page = Future(new TaskList(database, database.readOnlySession(TaskPages.all)))

  /** The page has a session of its own, as long as somebody looks at it: it knows what the user changed. */
  def task(id: UUID): Page = Future:
    val session = database.openSession()
    new TaskEditor(session.find[Task](id).getOrElse(throw new NoSuchElementException), session)

  def notFound: Page = Future.successful(new NotFound)

object TaskPages:
  private given reading: ExecutionContext = ExecutionContext.fromExecutor(Executors.newVirtualThreadPerTaskExecutor())

  /** What is still to do first, then in the order the tasks were made in. */
  def all(using Session): Seq[Task] = Session.current.query[Task].orderBy(_.done.asc).orderBy(_.id.asc).list
```

The document is the root, as in [rendering on the server](rendering.md#the-whole-document). One entry of its head names the
program that shows the page, and where it connects:

```scala src=ui-remote/src/main/scala/com/example/tasks/Document.scala#document
/** The whole document, `<html>` included, at `url`: once for the server's first answer, then for the browser that shows it. */
final class Document(url: String, database: Database)(using ExecutionContext) extends Html:
  private val router = new Router(Pages.routes(new TaskPages(database)), url, Pages.config)
  private val top    = new DocumentHead

  /** The page's HTTP status. */
  def status: Int = router.responseStatus.get

  override def compose(): Unit =
    DocumentHead.provide(top)(using this)
    Router.provide(router)(using this)
    top.bind(
      HeadEntry.charset(),
      HeadEntry.meta("viewport", "width=device-width, initial-scale=1"),
      HeadEntry.title("Tasks"),
      HeadEntry.link("icon", "data:,"),
      HeadEntry.link("stylesheet", "/style.css"),
      RemoteClient.script(src = s"/${RemoteClient.fileName}", socket = "/ui")
    )(using this)
    render(this) {
      lang = "en"
      head {}
      body {
        header { routerLink(Pages(_.tasks)) { text("Tasks") {} } }
        main { child(router) {} }
      }
    }
```

## The server

Three things make it run. `RemoteUi` holds the pages that are open and says how one is made. An endpoint connects each browser
window to its page:

```scala src=ui-remote/src/main/scala/com/example/tasks/Site.scala#ui
/** The pages that are open, one for each browser window. */
@Singleton
class Ui(database: Database):
  val pages = new RemoteUi(visit => new Document(visit.url, database)(using visit.environment.executionContext))

/** Where the windows are connected to their pages. */
@ServerEndpoint("/ui")
class UiEndpoint(ui: Ui) extends RemoteEndpoint(ui.pages)

@Singleton
class Deployment:
  @Produces
  def deployment: DeploymentCustomizer = info =>
    WebSocketDeploymentInfo().addEndpoint(Reflection.of[UiEndpoint]).install(info.setResourceManager(Site.files))
```

And the first answer to every address is an ordinary page, rendered with the same document. It is there before any script
has run, and stays readable without one. The same servlet sends the program, `RemoteClient.source`; its file name changes with
its content, so the browser may keep it:

```scala src=ui-remote/src/main/scala/com/example/tasks/Site.scala#site
/** Every address: the file of that name in `public/`, the program that shows the pages, or a page's first answer. */
@WebServlet(urlPatterns = Array("/"))
class Site(database: Database) extends HttpServlet:
  override protected def doGet(request: HttpServletRequest, response: HttpServletResponse): Unit =
    val path = request.requestURI
    if path == s"/${RemoteClient.fileName}" then
      response.contentType = "text/javascript; charset=utf-8"
      // The name changes with the program.
      response.setHeader("Cache-Control", "public, max-age=31536000, immutable")
      response.writer.write(RemoteClient.source)
    else if Site.files.getResource(path).exists(!_.isDirectory) then
      request.servletContext.getNamedDispatcher("default").get.forward(request, response)
    else
      val environment        = UiServer.environment()
      given ExecutionContext = environment.executionContext
      val document           = new Document(path + request.queryString.fold("")("?" + _), database)
      val html               = Await.result(UiServer.renderToStringAsync(environment)(document), 15.seconds)
      response.status = document.status
      response.contentType = "text/html; charset=utf-8"
      response.setHeader("Cache-Control", "no-cache")
      response.writer.write("<!doctype html>" + html)
```

## A handler works on the database

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskList.scala#add
form(new Task) { fresh ?=>
  val title = input(_.title) { placeholder = "A new task"; ariaLabel = "Title" }
  button("Add") { buttonType("submit") }
  Messages.of(title)

  on("submit") { _ =>
    if fresh.validate() then
      later:
        database.session(Session.current.save(fresh.value.get))
        fresh.setModel(new Task)
        fresh.resetInteractionState()
  }
}
```

`later` is `RemoteUi.later`. A handler runs in a batch, in which nothing may wait, and the ORM refuses to load there. What is
inside `later` runs right after the handler, when the browser has been told what the handler changed, and may wait for the
database. The page's next events wait for it; no other page does.

A handler is the server's interface now. Check in it what the user may do, as a REST resource would. A validated form checks
the model's constraints on the server; the attribute `required` is checked by the browser only.

## A page that follows the database

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskList.scala#live
// Runs again after every commit that changed a task, wherever in the application that was.
if Rendering.isLive(using this) then
  val query = database.live:
    val now = TaskPages.all
    later(shown.set(now))(using this)
  own(Subscription.onClose(query.close()))
```

A [live query](../orm/index.md#live-queries) runs again after each commit that changed what it read, and `later` brings the
result into this page. What one user adds, the others see, and no handler has to know who is looking. `Rendering.isLive` is
`false` for the first answer, which is rendered once and thrown away.

A `Property` belongs to one page. What several pages show together, each of them reads for itself.

## A form over an entity

A page may keep a session of the ORM for as long as it is open, and bind a form to the entity itself:

```scala src=ui-remote/src/main/scala/com/example/tasks/TaskEditor.scala#save
/** Back to the list, unless somebody else changed the task since this page read it. */
def finish(change: => Unit): Unit = later:
  try
    change
    Router.navigate(Pages(_.tasks))
  catch case _: StaleAggregate => problem.set("Somebody changed this task in the meantime. Please reload the page.")

button("Save") { buttonType("submit") }
button("Delete") {
  buttonType("button")
  onClick(_ => finish(session.delete(task)))
}

on("submit")(_ => if edited.validate() then finish(session.save(task)))
```

The entity knows the version it was loaded with. When somebody else has saved it since, `save` fails with `StaleAggregate`, and
the page says so.

## Long lists

[`tableView`](table.md), [`virtualList`](virtual-list.md) and [`dataGrid`](data-grid.md) make the rows that are seen and a screen
of them on either side, whether there are fifty or a hundred thousand. With a [remote list](remote-data.md) the page reads no
more than these from the database:

```scala src=next/server/src/main/scala/next/TaskTable.scala#table
final case class Rows(from: Int, count: Int, sorting: Seq[RemoteSort] = Nil)

/** Every task there is, a hundred thousand as well as ten: the page has the rows that are seen and a few around them. */
final class TaskTable(database: Database, reading: ExecutionContext)(using page: ExecutionContext) extends ElementComponent:
  val tagName = "section"

  private def read(rows: Rows): Future[RemotePage[Task, Rows]] = Future {
    database.readOnlySession {
      val query  = Session.current.query[Task]
      val sorted = rows.sorting.headOption match
        case Some(sort) if sort.ascending => query.orderBy(_.title.asc)
        case Some(_)                      => query.orderBy(_.title.desc)
        case None                         => query.orderBy(_.id.asc)
      RemotePage(sorted.offset(rows.from).limit(rows.count).list, offset = Some(rows.from), totalCount = Some(query.count.toInt))
    }
  }(using reading)                                                  // threads of the application's, not the page's

  private val tasks = new RemoteListProperty[Task, Rows](
    RemoteLoader(read),
    Rows(from = 0, count = 50),
    executionContext = page,
    sortUpdater = Some((rows, sorting) => rows.copy(sorting = sorting)),
    rangeQueryUpdater = Some((rows, from, count) => rows.copy(from = from, count = count))
  )

  override def compose(): Unit =
    render(this) {
      div {
        style { height = "480px"; display = "flex" }                // without a height it would grow with its rows
        tableView(tasks) {
          column[Task, String]("Title") { prefWidth = 400; sortable = true; sortKey = "title"; cellValueFactory = _.value.title }
          column[Task, Boolean]("Done") { prefWidth = 100; cellValueFactory = _.value.done }
        }
      }
    }
```

* The loader reads on a pool of the application's, `reading`; the list gets the page's execution context, which is
  `visit.environment.executionContext` where the document is made.
* Give the list a height, of its own or of what is around it. Without one it grows with its rows.
* `crawlable = true` with a `crawlId` keeps position and order over a reload, and over a restart of the server.

Scrolling, sorting, selecting, [editing](table-editing.md), the menu of the columns and `scrollTo` work as in the browser.

## When the connection is lost

* **For 30 seconds** the page lives on without its browser. One that comes back in time finds everything as it was, and what
  happened meanwhile. Nothing is lost and nothing is done twice.
* **After that, or after a restart of the server,** the page is made again at the address the browser shows. What the user typed
  and had not saved is put back into the controls, by their `name`, where it is unique in the page.
* Other state is gone. What has to survive a restart belongs into the address or into the database.

The browser's program connects again by itself.

## Who is asking

`RemoteEndpoint.caller(session)` says who a connection belongs to, from its [handshake](../websocket/index.md#the-handshake).
Override it where people sign in: a page is given back only to the caller who opened it. Which origins may connect is the
WebSocket deployment's to say, by default the server's own.

## What stays the browser's

When a handler on the server runs, the browser has long acted. So a default that has to be prevented is
[declared where the handler is](events.md#keys-and-prevented-defaults), `onKey("Enter")` or
`on("contextmenu", preventDefault = true)`; `event.preventDefault()` inside the handler comes too late. `event.details` says
which key and where the pointer was, on both sides; `event.raw` is the browser's event only in the browser.

What needs the browser's own objects is not there:

| Does not work | Instead |
|---|---|
| dragging: a table's column, a window; fitting a column to its content | a table's columns move with Alt+Shift+Arrow and change their width with the arrow keys at the edge; CSS for windows |
| `dom.window`, canvas, the clipboard, [passkeys](webauthn.md) | a page in the browser |
| the content of a chosen file: the page only hears that one was chosen | an ordinary upload by HTTP |

## Settings and cost

`new RemoteUi(page, RemoteSettings.default.withKeepFor(1.minute))` changes them:

| Setting | Default | |
|---|---|---|
| `keepFor` | 30 seconds | how long a page lives on without its browser |
| `maxPages` | 10,000 | pages at once. A browser beyond it keeps the first answer and asks again later |
| `loadFor` | 5 seconds | how long a new page may load before it is shown as it is by then |
| `environment` | `UiServer.environment()` | the environment of each page: its language, its error handler |

Measured with the application above on SQLite (December 2026, JDK 25): a page is about 90 KB of memory on the server, and 10 KB
more for each row of a plain list; one with a table over 100,000 rows is 1.7 to 2.8 MB. A change in one window is in another
after 2 to 42 ms on one machine, and in all of 2,000 open pages after about 0.4 s. As a native image the application is 45 MB
and needs no configuration.

Several servers need no shared state. A browser has to come back to its own server only within the 30 seconds; elsewhere it gets
a new page. A `ChangeRelay` tells the [live queries of the others](../orm/index.md#several-servers) about each commit.

<!-- pages: written by docsSync -->

---

[← Calling the server](server-calls.md) · [Contents](../../SUMMARY.md) · [CDI in the tree →](cdi.md)
