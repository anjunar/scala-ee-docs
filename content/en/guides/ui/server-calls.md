# Calling the server

A component calls the server through the [JAX-RS contract](../jax-rs/index.md#one-contract-for-server-and-client) that the
server implements. `scala-ee-ui-rest` adds what a page needs on top: a call belongs to the component that made it.

## The contract

```scala src=guides/ui-services/src/main/scala/guides/services/Tasks.scala#contract
@reflect final class Task:
  val id                                   = Property("")
  @NotBlank @Size(max = 40) val title      = Property("")
  val done                                 = Property(false)

/** What the server implements and the browser calls. */
@Path("/tasks")
trait TasksApi:
  @GET @Produces("application/json")
  def list(): Seq[Task]

  @POST @Consumes("application/json") @Produces("application/json")
  def add(task: Task): Task

  @PUT @Path("/{id}") @Consumes("application/json") @Produces("application/json")
  def save(@PathParam id: String, task: Task): Task
```

The model is the one a [form](forms.md) binds, with its holders and its constraints. There is no second class for the wire and
no second description of the addresses: rename a method here, and both sides stop compiling until they agree.

## A page with data

<details><summary>Imports</summary>

```scala src=guides/ui-services/src/main/scala/guides/services/TasksPage.scala#imports
import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.rs.client.DeferredCalls
import com.anjunar.scalaee.ui.cdi.inject
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.forms.InputContainer.inputContainer
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.FetchComponent.fetch
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.rest.{Calls, ServerViolations}
import com.anjunar.scalaee.ui.statement.{foreach, when}

import scala.concurrent.ExecutionContext
import scala.util.{Failure, Success}
```

</details>

```scala src=guides/ui-services/src/main/scala/guides/services/TasksPage.scala#page
final class TasksPage extends ElementComponent:
  val tagName = "main"

  private val shown = ListProperty[Task]()

  override def compose(): Unit =
    given ExecutionContext = environment.executionContext
    render(this) {
      val tasks = inject[DeferredCalls[TasksApi]]         // the client: a bean

      heading(1) { text("Tasks") {} }
      fetch(() => Calls.call(tasks)(_.list())(shown.setAll)) { _ =>
        ul { foreach(shown)(task => child(new TaskRow(tasks, task)) {}) }
        child(new NewTask(tasks, shown.add)) {}
      } { error =>
        paragraph { classes = "error"; text(s"No tasks: ${error.getMessage}") {} }
      }
    }
```

`DeferredCalls[TasksApi]` is the client. The contract is written without `Future`, as a server implements it, and the client
gives one for every call. Here it is a [bean](cdi.md), and a constructor parameter does as well.

`Calls.call(tasks)(_.list())(shown.setAll)` names the client, the method, and what to do with the answer. Compared with the
plain `tasks(_.list()).foreach(shown.setAll)`:

* **It ends with the component.** When the visitor leaves the page, the request is cancelled and its answer is not delivered
  to a page that is gone.
* **It answers in the right place.** The last block runs on the [thread of the tree](state.md), in one batch, so several
  changes make one update.
* **A render waits for it.** On the server, the HTML is written when the answer is there.

`fetch` shows content once a `Future` has succeeded, and other content when it has failed. The page of a
[route](router.md) can load in the route instead, and then has its data when it is made.

## Failures

`Calls.callTry` hands over a `Try` in place of the value:

```scala src=guides/ui-services/src/main/scala/guides/services/TasksPage.scala#row
final class TaskRow(tasks: DeferredCalls[TasksApi], task: Task) extends ElementComponent:
  val tagName = "li"

  private val problem = Property("")

  override def compose(): Unit =
    render(this) {
      text(task.title) {}
      button(task.done.map(if _ then "Open again" else "Done")) { onClick(_ => toggle()) }
      when(problem.map(_.nonEmpty)) { paragraph { classes = "error"; text(problem) {} } }
    }

  private def toggle(): Unit =
    task.done.set(!task.done.get)                       // shown at once
    Calls.callTry(tasks)(_.save(task.id.get, task)) {
      case Success(_)     => problem.set("")
      case Failure(error) =>
        task.done.set(!task.done.get)                   // and taken back
        problem.set(s"Not saved: ${error.getMessage}")
    }(using this)
```

The row shows the change at once and takes it back when the server refuses. A failed call has one of JAX-RS's exceptions:
`NotFoundException`, `ForbiddenException` and the others for a status, with the response still readable, and
`ProcessingException` when no answer came.

`Calls.call` without `Try` gives a `Future` too. A failure that nobody handles there is lost, so use it where something else
shows it, as `fetch` does above.

## Saving a form

```scala src=guides/ui-services/src/main/scala/guides/services/TasksPage.scala#form
final class NewTask(tasks: DeferredCalls[TasksApi], added: Task => Unit)
    extends ElementComponent:
  val tagName = "div"

  private val sending = Property(false)
  private val problem = Property("")

  override def compose(): Unit =
    render(this) {
      form(new Task) { mounted ?=>
        inputContainer("New task") { input(_.title) {} }
        button("Add") { buttonType("submit"); disabled = sending }
        paragraph { classes = "error"; text(problem) {} }

        on("submit") { _ =>
          if mounted.validate() && !sending.get then
            sending.set(true)
            problem.set("")
            Calls.callTry(tasks)(_.add(mounted.valueProperty.get)) { answer =>
              sending.set(false)
              answer match
                case Success(saved) =>
                  added(saved)
                  mounted.setModel(new Task)            // an empty form again
                  mounted.resetInteractionState()
                case Failure(error) =>
                  ServerViolations.of(error) match
                    case Some(found) => mounted.setServerViolations(found)
                    case None        => problem.set(s"Not saved: ${error.getMessage}")
            }
        }
      }
    }
```

`validate()` checks what the browser can check. The server checks the same constraints again and adds what only it knows, such
as that a title is taken. It answers those as a
[problem document](../jax-rs/index.md#errors), and `ServerViolations.of(error)` reads it: `setServerViolations` then puts each
message at its [field](forms.md#what-the-server-objects-to), in the visitor's language where the server sent a template.

`Calls.callTry` finds its component in scope, which is the innermost one. In the handler above that is the form.

## Only the last call counts

Somebody who types a search sends a call for every letter, and the answers come in any order. `Latest` keeps the newest:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/server-calls#only-the-last-call-counts "component: ui/search")

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Calls.scala#imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.rs.client.Cancellation
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.Input.{input, stringValueProperty}
import com.anjunar.scalaee.ui.forms.InputContainer.inputContainer
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.rest.Latest
import com.anjunar.scalaee.ui.statement.foreach

import scala.concurrent.{Future, Promise}
import scala.scalajs.js.timers.{clearTimeout, setTimeout}
import scala.util.{Failure, Success}
```

</details>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Calls.scala#latest
final class SearchDemo extends ElementComponent:
  val tagName = "div"

  private val word  = Property("")
  private val found = Property(Vector.empty[String])
  private val note  = Property("Type quickly: only the last call is answered.")
  private var sent  = 0

  override def compose(): Unit =
    render(this) {
      val latest = Latest()                               // belongs to this component

      inputContainer("Title") {
        input("word", standalone = true) { own(stringValueProperty.bindBidirectional(word)) }
      }
      own(word.onChange { (_, sought) =>
        sent += 1
        val number = sent
        note.set(s"Call $number is on its way.")
        latest.callTry(Library.find(sought, _)) {
          case Success(titles) => found.set(titles); note.set(s"Call $number was answered.")
          case Failure(error)  => note.set(s"No answer: ${error.getMessage}")
        }
      })
      ul { foreach(found, identity)(title => li { text(title) {} }) }
      paragraph { classes = "demo-result"; text(note) {} }
    }
```

A call cancels the one before, and a cancelled call delivers nothing. This holds even for a function that does not know how to
stop. Each `Latest` counts for itself, so a page has one for its search and another for its list.

The example's server is a timer, so its calls are functions from a `Cancellation`. `Calls.call` and `Latest.call` take such a
function wherever there is no contract:

```scala src=guides/ui/src/main/scala/guides/ui/demo/Calls.scala#search-server
/** Stands for the server: an answer takes most of a second, and a call can be cancelled. */
object Library:
  def find(word: String, cancellation: Cancellation): Future[Vector[String]] =
    val answer = Promise[Vector[String]]()
    val timer  = setTimeout(700) {
      val titles = Book.shelf(8).map(_.title)
      answer.trySuccess(titles.filter(_.toLowerCase.contains(word.toLowerCase)))
    }
    cancellation.onCancel { () =>
      clearTimeout(timer)
      answer.tryFailure(RuntimeException("cancelled"))
    }
    answer.future
```

For a list that loads page by page, use a [remote list](remote-data.md); its loader makes the call.

## The client

```scala src=guides/ui-services/src/main/scala/guides/services/Beans.scala#client
@Singleton object Services:
  /** The calls of the contract, for the browser and for a render on the server. */
  @Produces @Singleton def tasks(request: RenderRequest): DeferredCalls[TasksApi] =
    ClientBuilder.newBuilder
      .register(JsonMapperFeature(JsonMapper.permitAll))
      .register(RenderRequestFilter(request))
      .build()
      .target("/api")
      .calls[TasksApi]
```

One client serves the whole application. Filters add what every call needs, such as a
[token](../jax-rs/index.md#calling-it) against forged requests. `RenderRequestFilter` is for the server.

## In a render on the server

The same page calls the same service when the server draws it, and two things are different there: an address such as `/api` has
no page to be relative to, and the visitor's cookie is in the request and not in a browser. `RenderRequest` holds both, the
[render](cdi.md#on-the-server) fills it, and `RenderRequestFilter` applies it to every call:

| In the browser | On the server |
|---|---|
| nothing changes | a relative address is completed with the origin of the request |
| the browser adds its cookies | the headers `cookie`, `accept-language` and `authorization` are passed on |

They are passed on to the request's own origin only. A call to another host carries nothing of the visitor's. The second
parameter of the filter names other headers.

Without CDI, implement the trait `RenderRequest` and make a client for each render.

## The answers travel with the page

> [!IMPORTANT]
> New in 1.2, which is not released yet. [What 1.2 brings](../../start/next.md) says how to try it.

The browser builds the page that the server rendered once more, to take it over, and so makes the same calls again.
`PageAnswers` spares them. It is a filter of the client, and the pages' code does not know of it. Both sides build the client of
a page the same way:

```scala src=next/server/src/main/scala/next/Answers.scala#answers-client
/** The client of one page, on the server and in the browser alike. */
def client(address: String, answers: PageAnswers): WebTarget =
  ClientBuilder.newBuilder.register(JsonMapperFeature(mapper)).register(answers).build().target(address)
```

On the server it records what the calls were answered, and `embedIn` puts that into the document:

```scala src=next/server/src/main/scala/next/Answers.scala#answers-server
val answers = PageAnswers.recording("http://127.0.0.1:8080")   // where its client calls its own server
val api     = client("http://127.0.0.1:8080/api", answers)
UiServer.renderToStringAsync()(document(api)).map(answers.embedIn)
```

In the browser it answers the same calls from there, and `finish` ends that once the page is live:

```scala src=next/client/src/main/scala/next/Boot.scala#answers-browser
val answers = PageAnswers.inPage()                             // what the server's calls were answered
val api     = client("/api", answers)
UiBrowser
  .boot(dom.document)(document(api))(Future(dom.window.location.reload()))
  .onComplete(_ => answers.finish())                           // from here on every call goes out
```

It keeps the GETs whose answers are JSON or text, and each answers one call. The document shows its reader all of them, also
what no component shows. A call that the server makes with a right of its own belongs to a client without the filter.

In 1.1 the page's loaders have to find the data in the document themselves.

## Sending what a form changed

`FormSession` is for a form that stays open and saves often, such as a page of settings. It keeps the document that the model was
loaded from:

| Member | What it does |
|---|---|
| `FormSession(model, mapper, view)` | takes the model as it is as the starting point. The [view](../json-mapper/index.md) says which members take part |
| `isChanged` | whether the model is different now, for "Save" and for a warning on leaving |
| `submit(send, form)` | sends the document and merges the answer into the same model. Violations go to the form |
| `reset()` | back to the starting point |
| `accept()` | the model as it is becomes the starting point, after it was loaded again |

The answer is merged, and the model's holders stay the same ones. The fields therefore keep their focus and their cursor, and a
version number that the server raised is in the model for the next save.

## Testing

The JAX-RS test kit answers the calls in the same process, and the [UI's](testing.md) draws the page:

```scala src=guides/ui-services/src/test/scala/guides/services/ServicesSuite.scala#page-test
/** The page over a server in memory: the calls run, without a network. */
private def page(): TestRoot =
  val server = RestTestKit.deploy(
    RestApplication.builder
      .resources(Reflection.of[MemoryTasks])
      .register(JsonMapperFeature(JsonMapper.permitAll))
      .instances(one)
  )
  val calls = server.clientBuilder
    .register(JsonMapperFeature(JsonMapper.permitAll))
    .build()
    .target(server.baseUri.toString)
    .calls[TasksApi]
  val beans = CdiTestKit.of().mock[DeferredCalls[TasksApi]](calls).start()

  val root = new TestRoot()
  val page = new TasksPage
  Cdi.provide(beans.container)(using page)             // what inject[T] finds
  TestRender.mount(page, root)
  root
```

<!-- pages: written by docsSync -->

---

[← Virtual list](virtual-list.md) · [Contents](../../SUMMARY.md) · [UI Remote →](remote.md)
