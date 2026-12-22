package next

import java.util.UUID

import scala.concurrent.{ExecutionContext, Future}

import com.anjunar.scalaee.orm.{Database, Session}
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Body.body
import com.anjunar.scalaee.ui.html.Head.head
import com.anjunar.scalaee.ui.html.{DocumentHead, ElementComponent, HeadEntry, Html}
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.ssr.UiServer
// #pages-imports
import com.anjunar.scalaee.ui.router.{At, Page, PageContract, QueryValue, RouteFailure, RouterConfig}
// #pages-imports

// #pages-contract
final case class Filter(q: String = "", page: Int = 1) derives QueryValue

trait Pages:
  @At("/")
  def tasks(filter: Filter = Filter()): Page

  @At("/tasks/:id")
  def task(id: UUID): Page

  @At("/not-found", status = 404)
  def notFound: Page

object Pages extends PageContract[Pages]
// #pages-contract

// #pages-implementation
final class TaskPages(store: Store)(using ExecutionContext) extends Pages:
  def tasks(filter: Filter): Page = store.search(filter.q, filter.page).map(new TaskListPage(_, filter))
  def task(id: UUID): Page        = store.read(id).map(new TaskPage(_))
  def notFound: Page              = Future.successful(new NotFoundPage)
// #pages-implementation

object TaskPages:
  // #pages-router
  val config = RouterConfig(
    renderErrorsOnServer = true,
    onFailure =
      case RouteFailure.NotMatched(_) => Some(Pages(_.notFound).path)
      case _                          => None
  )

  def router(store: Store, url: String)(using ExecutionContext): Router =
    new Router(Pages.routes(new TaskPages(store)), url, config)
  // #pages-router

/** Where the pages' data comes from: here a database, in a browser a client of the server. */
trait Store:
  def search(text: String, page: Int): Future[Seq[Task]]
  def read(id: UUID): Future[Task]

final class DatabaseStore(database: Database)(using ExecutionContext) extends Store:
  def search(text: String, page: Int): Future[Seq[Task]] =
    Future(database.readOnlySession(Task.all.filter(_.title.get.contains(text)).slice((page - 1) * 20, page * 20)))
  def read(id: UUID): Future[Task] = Future(database.readOnlySession(Session.current.get[Task](id)))

final class TaskListPage(tasks: Seq[Task], filter: Filter) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      heading(1) { text("Tasks") {} }
      ul {
        // #pages-links
        tasks.foreach { task =>
          li { routerLink(Pages(_.task(task.id.get))) { text(task.title) {} } }               // /tasks/0193…
        }
        routerLink(Pages(_.tasks(filter.copy(page = filter.page + 1)))) { text("Next") {} }  // /?q=tea&page=2
        // #pages-links
      }
    }

final class TaskPage(task: Task) extends ElementComponent:
  val tagName = "section"
  override def compose(): Unit =
    render(this) {
      heading(1) { text(task.title) {} }
      routerLink(Pages(_.tasks())) { text("All tasks") {} }
    }

final class NotFoundPage extends ElementComponent:
  val tagName = "section"
  override def compose(): Unit = render(this) { heading(1) { text("There is no such page") {} } }

/** The whole document at `url`; `top` is what its head has beside the title. */
final class Document(url: String, store: Store, top: HeadEntry*)(using ExecutionContext) extends Html:
  private val router = TaskPages.router(store, url)
  private val header = new DocumentHead

  def status: Int = router.responseStatus.get

  override def compose(): Unit =
    DocumentHead.provide(header)(using this)
    Router.provide(router)(using this)
    header.bind(HeadEntry.charset() +: HeadEntry.title("Tasks") +: top*)(using this)
    render(this) {
      head {}
      body { child(router) {} }
    }

object Rendered:
  // #jvm-render
  /** The page at `url` as HTML, on the JVM or in its native image: any number at a time. */
  def html(url: String, store: Store): Future[String] =
    val environment        = UiServer.environment()
    given ExecutionContext = environment.executionContext          // the page's futures continue in its own turns
    UiServer.renderToStringAsync(environment)(new Document(url, store))
  // #jvm-render
