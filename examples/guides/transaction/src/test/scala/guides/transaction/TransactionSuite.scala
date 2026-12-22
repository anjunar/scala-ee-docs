package guides.transaction

import java.nio.file.{Files, Path}

import scala.concurrent.duration.*

import com.anjunar.scalaee.cdi.testkit.CdiTestKit
import com.anjunar.scalaee.mail.smtp.{SmtpClient, SmtpSettings}
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.cdi.OrmExtension
import com.anjunar.scalaee.orm.sqlite.Sqlite
import com.anjunar.scalaee.orm.sqlite.jdbc.SqliteJdbcSource
import com.anjunar.scalaee.reflection.Reflection

// #test-imports
import com.anjunar.scalaee.mail.testkit.{Fault, ServerConfig, Step, TestSmtpServer}
import com.anjunar.scalaee.transaction.{Heuristic, MemoryLog, Recovery}
import com.anjunar.scalaee.transaction.{TransactionListener, TransactionManager, TransactionSettings}
// #test-imports

class TransactionSuite extends munit.FunSuite:

  private var directory: Path          = null
  private var source: SqliteJdbcSource = null
  private var db: Database             = null

  override def beforeEach(context: BeforeEach): Unit =
    directory = Files.createTempDirectory("guide-transaction-")
    source = SqliteJdbcSource.file(directory.resolve("shop.db"))
    db = new Database(source, dialect = Sqlite.dialect)

  override def afterEach(context: AfterEach): Unit =
    source.close()
    Files.list(directory).forEach(Files.delete(_))
    Files.delete(directory)

  private def client(server: => TestSmtpServer): SmtpClient =
    SmtpClient(SmtpSettings("relay.example.org"), (h, p, t, o) => server.connector.connect(h, p, t, o))
  private def orders: Vector[String] =
    db.session(Session.current.query[Order].orderBy(_.number.asc).list.map(_.number.get))
  private def subjects(server: TestSmtpServer): Vector[String] =
    server.messages.flatMap(_.message.subject)

  test("an order and its mail, or neither"):
    val server = TestSmtpServer()
    val shop   = Shop(db, client(server))
    shop.migrate()
    // #both
    val order = shop.place("2026-1", "ada@example.org")
    assertEquals(orders, Vector("2026-1"))
    assertEquals(subjects(server), Vector("Your order 2026-1"))

    intercept[IllegalStateException]:
      shop.transactions.transaction:
        shop.mailer.send(Mails.confirmation(order))
        throw new IllegalStateException("something failed")
    assertEquals(server.messages.size, 1) // the second mail was never sent
    // #both
    shop.placeAll(Seq("2026-2", "2026-3"), "ada@example.org")
    assertEquals(subjects(server).size, 3)

  test("a relay that is away, and one that refuses"):
    // #later
    var now      = System.currentTimeMillis() // a clock the test moves
    val settings = TransactionSettings(clock = () => now, listener = TransactionListener.none)
    var server   = TestSmtpServer(ServerConfig(faults = Seq(Fault.Refuse))) // nobody answers
    val shop     = Shop(db, client(server), settings)
    shop.migrate()

    shop.place("2026-1", "ada@example.org") // no exception: the order stands
    assertEquals(orders, Vector("2026-1"))

    server = TestSmtpServer() // the relay is back
    now += 60_000             // the first pause is over
    assertEquals(shop.transactions.recover(), Recovery(finished = 1)) // the worker's call
    assertEquals(subjects(server), Vector("Your order 2026-1"))
    // #later

    // #parked
    val refusal = Fault.Reply(Step.Rcpt, "550 5.1.1 no such user")
    server = TestSmtpServer(ServerConfig(faults = Seq(refusal)))
    shop.place("2026-2", "nobody@example.org")

    val manager = shop.transactions.manager
    val branch  = manager.parked.head // refused for good
    assertEquals(branch.heuristic, Some(Heuristic.RolledBack))
    assert(branch.error.get.contains("550"))

    server = TestSmtpServer()
    manager.retry(branch.id) // or forget(branch.id)
    shop.transactions.recover()
    assertEquals(subjects(server), Vector("Your order 2026-2"))
    // #parked

  test("the worker sends what is left over"):
    val server = TestSmtpServer()
    val shop   = Shop(db, client(server))
    shop.migrate()
    val worker = shop.start()
    shop.place("2026-1", "ada@example.org")
    worker.close()
    assertEquals(server.messages.size, 1)

  test("a bean's method"):
    val server = TestSmtpServer()
    Running.shop = Shop(db, client(server))
    Running.shop.migrate()
    val order = Order()
    order.number.set("2026-1")
    order.email.set("ada@example.org")
    val beans = Seq("OrderDesk", "Producers").map(n => Reflection.registry.find(s"guides.transaction.$n").get)
    CdiTestKit.of(beans*).extensions(OrmExtension()).run: container =>
      container.inRequest(container.select[OrderDesk].get.place(order))
    assertEquals((orders, subjects(server)), (Vector("2026-1"), Vector("Your order 2026-1")))

  test("a file beside its row"):
    val files = FileStore(directory, abandoned = 0.millis)
    // #files-use
    // with a database: OrmTransactions(db, Seq(mailer, files))
    val manager = TransactionManager(new MemoryLog, Seq(files))
    manager.transaction:
      files.write("invoice.pdf", Array[Byte](1, 2, 3))
      assert(!Files.exists(directory.resolve("invoice.pdf"))) // not before the commit
    assert(Files.exists(directory.resolve("invoice.pdf")))
    // #files-use
    intercept[IllegalStateException]:
      manager.transaction { files.write("lost.pdf", Array[Byte](1)); throw new IllegalStateException("no") }
    assert(!Files.exists(directory.resolve("lost.pdf")))
    // a process that ended between phase 1 and the decision, and one that ended right after it
    val undecided = manager.begin()
    files.write("undecided.pdf", Array[Byte](1))(using undecided.transaction)
    undecided.prepare()
    val decided = manager.begin()
    files.write("decided.pdf", Array[Byte](1))(using decided.transaction)
    manager.log.write(decided.prepare().map(_.copy(due = 0)))
    Thread.sleep(20)
    assertEquals(manager.recover(), Recovery(finished = 1, rolledBack = 1))
    val left = directory.toFile.list.toSeq.filter(_.contains("pdf")).sorted
    assertEquals(left, Seq("decided.pdf", "invoice.pdf"))
