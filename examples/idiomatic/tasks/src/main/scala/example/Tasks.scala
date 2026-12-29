package example

// #model
import com.anjunar.scalaee.idiomatic.*
import java.util.UUID

final case class Task(title: String, estimate: Int,
                      id: UUID, version: Long = -1L)

object TaskRules extends Rules[Task]:
  field(_.title)(notBlank, size(max = 80))
  field(_.estimate)(min(1))

object Tasks extends Table[Task]("tasks", TaskRules):
  index(_.title)
// #model

import com.anjunar.scalaee.orm.{Database, Session}

def demonstrate(task: Task)(using Session): Unit =
  // #queries
  val titles = Tasks.filter(_.estimate >= 2).sortBy(_.title.asc).map(_.title).list
  val saved = Tasks.save(task.copy(title = "Revised"))
  Tasks.filter(_.estimate < 3).update(_.estimate := 3)
  Tasks.filter(_.estimate === 2).delete()
  // #queries
  assert(titles.contains(task.title))
  assert(saved.version == task.version + 1)

// #contract
trait TasksApi:
  def read(id: UUID): Task
  def create(task: Task): Task

object TasksApi extends Contract[TasksApi]("/tasks"):
  get("/{id}")(_.read)
  post("")(_.create)
// #contract

final class TasksService(db: Database) extends TasksApi:
  def read(id: UUID): Task = db.session { Tasks.get(id) }
  def create(task: Task): Task = db.session { Tasks.save(task) }

object TaskJson extends JsonBinding[Task]:
  members(_.name(_.title, "summary"))

object ApplicationModule extends Module:
  val database = provide[Database](DemoDatabase.open()).onClose(_.source.close())
  val tasks = bind[TasksApi].to[TasksService]

import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.forms.{Form, Input}

// #form
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.valueInput

def editor(task: Task)(using AbstractComponent): Form[Task] =
  form(task) {
    valueInput(_.title) {}
    valueInput(_.estimate) {}
  }
// #form
