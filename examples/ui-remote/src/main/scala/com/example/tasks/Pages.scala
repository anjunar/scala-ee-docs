package com.example.tasks

import com.anjunar.scalaee.orm.{Database, Session, asc}
import com.anjunar.scalaee.ui.router.{At, Page, PageContract, RouteFailure, RouterConfig}

import java.util.UUID
import java.util.concurrent.Executors
import scala.concurrent.{ExecutionContext, Future}

// #pages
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
// #pages

object Pages extends PageContract[Pages]:
  /** An address without a page, and a page whose task is not there, show `notFound`. */
  val config: RouterConfig = RouterConfig(
    basePath = "/",
    renderErrorsOnServer = true,
    onFailure =
      case RouteFailure.NotMatched(_) | RouteFailure.LoadFailed(_: NoSuchElementException, _) => Some(Pages(_.notFound).path)
      case _                                                                                  => None
  )

// #loading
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
// #loading
