// #store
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
// #store

// #resource
/** The resource: the contract's paths and media types, implemented. CDI gives it the store. */
class TasksResource(store: TaskStore) extends TasksApi:

  override def list(): Future[Seq[Task]] = Future.successful(store.all)

  override def add(task: Task): Future[Task] = Future.successful(store.add(task))
// #resource
