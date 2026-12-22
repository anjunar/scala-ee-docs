package next

import java.nio.file.Path

import com.anjunar.scalaee.orm.{Database, Root, Session, asc}
import com.anjunar.scalaee.orm.ddl.DdlManager
import com.anjunar.scalaee.orm.sqlite.Sqlite
import com.anjunar.scalaee.orm.sqlite.jdbc.SqliteJdbcSource
import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.reflection.Reflection

/** What the examples of this build are about: a row of the table `task`. */
class Task extends Root:
  val title = Property("")
  val done  = Property(false)

object Task:
  def apply(title: String): Task =
    val task = new Task
    task.title.set(title)
    task

  def all(using Session): Seq[Task] = Session.current.query[Task].orderBy(_.id.asc).list

object Data:
  def open(file: Path): Database =
    val database = new Database(SqliteJdbcSource.file(file), dialect = Sqlite.dialect)
    new DdlManager(database, Sqlite.ddl).migrate(roots = Reflection.of[Task])
    database
