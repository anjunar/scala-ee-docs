package example

import com.anjunar.scalaee.orm.Database
import com.anjunar.scalaee.orm.sqlite.Sqlite
import com.anjunar.scalaee.orm.sqlite.jdbc.SqliteJdbcSource
import com.anjunar.scalaee.reflection.Reflection

object DemoDatabase:
  def open(): Database =
    val db = new Database(new SqliteJdbcSource("jdbc:sqlite::memory:", maxIdle = 1), dialect = Sqlite.dialect)
    db.recreateSchema(Reflection.of[Task])
    db
