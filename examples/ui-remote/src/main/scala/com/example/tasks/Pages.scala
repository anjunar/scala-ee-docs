package com.example.tasks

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

  @At("/table")
  def table: Page

  @At("/progress")
  def progress: Page

  @At("/not-found", status = 404)
  def notFound: Page
// #pages

object Pages extends PageContract[Pages]:
  /** An address without a page, and a page whose task is not there, show `notFound`. */
  val config: RouterConfig = RouterConfig(
    renderErrorsOnServer = true, // the first answer is that page too, with its status
    onFailure =
      case RouteFailure.NotMatched(_) | RouteFailure.LoadFailed(_: NoSuchElementException, _) => Some(Pages(_.notFound).path)
      case _                                                                                  => None
  )

// #loading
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
// #loading
