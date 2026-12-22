package next

import com.anjunar.scalaee.orm.{ChangeRelay, Database, LiveQuery, Session, asc}
import com.anjunar.scalaee.orm.jdbc.JdbcSource

final class LiveQueries(database: Database):

  def titles(show: Seq[String] => Unit): LiveQuery =
    // #live
    val open = database.live:                    // runs now, and after each commit that changed what it read
      val tasks = Session.current.query[Task].orderBy(_.id.asc).list
      show(tasks.map(_.title.get))
    // #live
    open

object Several:
  def relay(database: Database, source: JdbcSource): ChangeRelay =
    // #relay
    ChangeRelay(database, source)                // on each server, for as long as it runs
    // #relay
