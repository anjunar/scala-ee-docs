package example

import com.anjunar.scalaee.orm.Database
import com.anjunar.scalaee.orm.sqlite.Sqlite
import com.anjunar.scalaee.orm.sqlite.node.NodeSqliteSource
import com.anjunar.scalaee.reflection.Reflection

object DemoDatabase:
  def open(): Database =
    val db = new Database(new NodeSqliteSource(":memory:", maxIdle = 1), dialect = Sqlite.dialect)
    db.recreateSchema(Reflection.of[Task])
    db
