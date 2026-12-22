package guides.transaction

// #two-imports
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.jdbc.JdbcSource
import com.anjunar.scalaee.transaction.orm.{OrmTransactions, PreparedSource}
// #two-imports

/** Two PostgreSQL databases. It needs servers, so this guide's tests only compile it; the member's own run it. */
// #two
final class TwoDatabases(shopUrl: String, auditUrl: String):
  val shop         = new Database(new JdbcSource(shopUrl))
  val audit        = PreparedSource("audit", new JdbcSource(auditUrl), node = "app-1")
  val auditDb      = new Database(audit)
  val transactions = OrmTransactions(shop, Seq(audit))

  audit.check() // refuses a server that cannot prepare

  def place(order: Order, entry: AuditEntry): Unit =
    transactions.transaction:
      Session.current.save(order)
      audit.session(auditDb).save(entry) // in the same transaction
// #two
