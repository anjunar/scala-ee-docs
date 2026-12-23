package com.example.tasks

import com.anjunar.scalaee.cdi.inject.{Disposes, Produces, Singleton}
import com.anjunar.scalaee.orm.{Database, Root}
import com.anjunar.scalaee.orm.ddl.{DdlManager, MigrationOptions}
import com.anjunar.scalaee.orm.sqlite.Sqlite
import com.anjunar.scalaee.orm.sqlite.jdbc.SqliteJdbcSource
import com.anjunar.scalaee.reflection.{ClassKind, Reflection}

import java.nio.file.{Files, Path}

/** The database: one SQLite file, `data/tasks.db` or where `DATABASE` says. */
@Singleton
class Data:
  @Produces
  @Singleton
  def database: Database = Data.open(Path.of(sys.env.getOrElse("DATABASE", "data/tasks.db")))

  def close(@Disposes database: Database): Unit = database.source.close()

object Data:
  /** What a new version of the model needs to know about the rows that are there. The server says so and does not start
    * when it is missing, and nothing has changed then.
    *   - A member that goes takes its values with it: `approvals = Set("drop:task.note")`.
    *   - A new member needs a value in the old rows, unless it is a `Property[Option[String]]`:
    *     `backfills = Seq(Backfill("task-place", "task", "place", Fill.text("")))`.
    */
  private val changes = MigrationOptions()

  /** Opens the file, which is made if it is missing, and brings its tables to the model: every class that extends `Root`. */
  def open(file: Path): Database =
    Files.createDirectories(file.toAbsolutePath.getParent)
    val database = new Database(SqliteJdbcSource.file(file), dialect = Sqlite.dialect)
    val roots    = Reflection.registry.subtypesOf[Root].filter(c => c.kind == ClassKind.Class && !c.modifiers.isAbstract)
    new DdlManager(database, Sqlite.ddl).migrate(changes, roots*)
    database
