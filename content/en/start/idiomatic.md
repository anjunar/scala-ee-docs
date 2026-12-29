# Scala EE 2.0 and the Idiomatic frontend

Scala EE 2.0 adds a Scala-oriented frontend for the existing runtime engines. Applications can persist ordinary case classes, put validation constraints in Scala objects, configure CDI with modules and declare HTTP routes beside a shared service trait. Property-based models and the annotation APIs continue to be supported.

## Version 2.0.0

The family uses `2.0.0` for the Scala EE libraries and the corresponding sbt plugins, with compatible `2.0.1` updates for UI and Remote. Ember uses `4.0.0`. The [scala-ee-idiomatic](https://github.com/anjunar/scala-ee-idiomatic) build contains the libraries and runnable integration pilots. Each library has JVM and Scala.js artifacts.

| Module | API |
| --- | --- |
| `scala-ee-idiomatic-core` | Lifted fields and predicates |
| `scala-ee-idiomatic-validation` | `Rules[T]` |
| `scala-ee-idiomatic-orm` | `Table[T]`, typed queries and case-class aggregate writes |
| `scala-ee-idiomatic-cdi` | `Module` |
| `scala-ee-idiomatic-json` | `JsonBinding[T]` and `JsonBindings.install` |
| `scala-ee-idiomatic-rs` | `Contract[T]` |
| `scala-ee-idiomatic-websocket` | `SocketRoutes` and `Endpoint` |

Enable Scala EE Reflection in the application modules. With `reflectionScope := ReflectionScope.Annotated`, definition objects cause the model types in their generic signatures to be described at build time.

## Model, validation and persistence

```scala src=idiomatic/tasks/src/main/scala/example/Tasks.scala#model
import com.anjunar.scalaee.idiomatic.*
import java.util.UUID

final case class Task(title: String, estimate: Int,
                      id: UUID, version: Long = -1L)

object TaskRules extends Rules[Task]:
  field(_.title)(notBlank, size(max = 80))
  field(_.estimate)(min(1))

object Tasks extends Table[Task]("tasks", TaskRules):
  index(_.title)
```

The table definition supplies the mapping. The rules are available to the regular validator and can supply SQL column lengths and supported check constraints. Within an ORM session, a query projects Scala values and a save yields the stored value with its new version.

```scala src=idiomatic/tasks/src/main/scala/example/Tasks.scala#queries
val titles = Tasks.filter(_.estimate >= 2).sortBy(_.title.asc).map(_.title).list
val saved = Tasks.save(task.copy(title = "Revised"))
Tasks.filter(_.estimate < 3).update(_.estimate := 3)
Tasks.filter(_.estimate === 2).delete()
```

Owned vectors belong to the aggregate. Use `Ref[T]` for another aggregate, `fetch(_.project)` for a batched reference load, and `Deferred[T]` for a large field that is read on demand. The `key(_.number)` and `version(_.revision)` declarations select alternative names for the UUID key and Long version fields. Table definitions also support tenant scopes, localized text and sealed single-table hierarchies.

## Wiring and contracts

Use a regular Scala trait for a REST service and declare the routes alongside it.

```scala src=idiomatic/tasks/src/main/scala/example/Tasks.scala#contract
trait TasksApi:
  def read(id: UUID): Task
  def create(task: Task): Task

object TasksApi extends Contract[TasksApi]("/tasks"):
  get("/{id}")(_.read)
  post("")(_.create)
```

The route macro checks the path parameters against the method. Simple parameters default to query parameters, and a complex value defaults to the body. The client uses `target.calls[TasksApi]` and the server implements the same trait. A CDI `Module` can bind the implementation and its constructor dependencies through `bind[TasksApi].to[TasksService]` and `singleton[TaskService]`, with producer and disposal declarations where needed.

Use `JsonBinding[Task]` to declare explicit wire names and other mapper options. The existing JSON Mapper also reads case-class constructor defaults. WebSocket endpoints can implement `Endpoint` and be installed with `SocketRoutes.endpoint[E]("/chat/{room}")`.

## Immutable forms

Scala EE UI forms can keep the edited case-class aggregate in a single `Property` and update it through generated copy operations.

```scala src=idiomatic/tasks/src/main/scala/example/Tasks.scala#form
import com.anjunar.scalaee.ui.forms.Form.form
import com.anjunar.scalaee.ui.forms.Input.valueInput

def editor(task: Task)(using AbstractComponent): Form[Task] =
  form(task) {
    valueInput(_.title) {}
    valueInput(_.estimate) {}
  }
```

The form reads the current value through `editor.value.get`. Value controls support nested case-class paths along with optional subforms and owned collection forms. Rules declared in `Rules[T]`, including nested rules and object checks, run through LiveValidation and the regular form lifecycle.

## Verification

The integration pilots in the Idiomatic build run against the existing runtime engines and build checks on JVM and Scala.js. The Native Image pilots exercise Reflection-generated metadata without runtime reflection. The other examples on this documentation site demonstrate the annotation-based APIs on 2.0.

<!-- pages: written by docsSync -->

---

[← What 2.0 brings](next.md) · [Contents](../SUMMARY.md) · [A blog, step by step →](../tutorial/index.md)
