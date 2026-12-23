# Transaction

Scala EE Transaction makes one transaction of a database's changes and what has to happen with them elsewhere: an order
is saved and its mail goes out, or neither. What a crash leaves half done is finished after the restart.

> [!NOTE]
> Transaction is not released yet. It is built and tested as 1.2.0-SNAPSHOT and works with the family's 1.1.0; until the
> release, `sbt publishAllLocal` in [its repository](https://github.com/anjunar/scala-ee-transaction) puts it into the
> local Ivy repository.

## What it is for

An application saves an order and sends a mail. Whichever it does first, a failure or a crash in between leaves one
without the other. The same holds for a change that belongs in two databases. A transaction of the
[ORM](../orm/index.md#transactions) cannot help there, since it ends at its database.

Transaction puts the rest into the same unit. It takes the place of Jakarta Transactions, and its model is Narayana, the
transaction manager of WildFly and Quarkus: two-phase commit, a log, a recovery manager, and a list of what only a person
can decide. A transaction that touches nothing but one database does not need it.

| Platform | ORM and mail | Second database | Recovery |
|---|---|---|---|
| JVM | yes, over PostgreSQL and SQLite | PostgreSQL | `RecoveryWorker`, a thread |
| Node.js | yes, tested over SQLite | PostgreSQL, compiled and not tested yet | the application calls `recover()` |

Native images have not been checked yet.

## How it works

1. **Prepare.** Before the ORM's transaction commits, everyone who takes part gets ready: a mail is written, a second
   database prepares its transaction. Whoever cannot, stops it, and everything rolls back.
2. **Decide.** What is left to do is written into the table `transaction_log`, in the same database and the same
   transaction as the order. So one commit decides about everything: with it stand the order and the promise, without it
   neither.
3. **Finish.** The mail is sent, the second database commits, and the row goes away. If the process ends before that, the
   row is still there, and recovery finishes it after the next start.

The table is empty except for what is not finished. A mail is in it with its whole text until the relay has it, so it
needs the same protection as the rest of the database.

## The build

```sbt src=guides/build.sbt#transaction
// Not on Maven Central yet: `sbt publishAllLocal` in anjunar/scala-ee-transaction first.
val scalaEeTransaction = "1.2.0-SNAPSHOT"

lazy val transaction = project
  .in(file("transaction"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // the entities and the beans
    libraryDependencies ++= Seq(
      "com.anjunar" %% "scala-ee-transaction-orm"  % scalaEeTransaction,
      "com.anjunar" %% "scala-ee-transaction-mail" % scalaEeTransaction,
      ee("scala-ee-orm-sqlite-jdbc"),
      ee("scala-ee-orm-jdbc"),            // PostgreSQL, for the second database
      ee("scala-ee-orm-ddl"),             // creates the tables, the log's too
      ee("scala-ee-orm-cdi"),             // @Transactional
      ee("scala-ee-cdi-testkit")  % Test,
      ee("scala-ee-mail-testkit") % Test, // a relay in memory, with faults
      munit
    )
  )
```

| Artifact | What it adds |
|---|---|
| `scala-ee-transaction` | `TransactionManager`, `Transaction`, `Participant`, `Resource`, the log's interface, `RecoveryWorker` on the JVM; depends on the Scala library only |
| `scala-ee-transaction-orm` | `OrmTransactions` and the log's table; `PreparedSource` for a second PostgreSQL database |
| `scala-ee-transaction-mail` | `TransactionalMailer` over Mail's `SmtpClient` |

The ORM and Mail stay as they are; neither knows of Transaction.

## An order and its mail

```scala src=guides/transaction/src/main/scala/guides/transaction/Shop.scala#imports
import com.anjunar.scalaee.mail.smtp.SmtpClient
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.transaction.{RecoveryWorker, TransactionSettings}
import com.anjunar.scalaee.transaction.mail.{Delivery, TransactionalMailer}
import com.anjunar.scalaee.transaction.orm.{LoggedBranch, OrmTransactions}
```

```scala src=guides/transaction/src/main/scala/guides/transaction/Shop.scala#shop
final class Shop(
    db: Database,
    smtp: SmtpClient,
    settings: TransactionSettings = TransactionSettings()
):
  val mailer = TransactionalMailer(smtp)

  /** The database that decides, and what else may take part. */
  val transactions = OrmTransactions(db, Seq(mailer), settings)

  /** The log is a table beside the application's own. */
  def migrate(): Unit =
    new DdlManager(db, Sqlite.ddl)
      .migrate(Reflection.of[Order], Reflection.of[LoggedBranch])

  def place(number: String, email: String): Order =
    transactions.transaction:                 // a session and its transaction
      val order = Order()
      order.number.set(number)
      order.email.set(email)
      Session.current.save(order)
      mailer.send(Mails.confirmation(order))  // written now, sent after the commit
      order
```

`send` returns the mail's `Message-ID` and writes the message at once, so a mail that cannot be written, without a
recipient or with a line break in its subject, fails while there is still something to roll back. It goes out after the
commit, before `place` returns.

```scala src=guides/transaction/src/test/scala/guides/transaction/TransactionSuite.scala#both
val order = shop.place("2026-1", "ada@example.org")
assertEquals(orders, Vector("2026-1"))
assertEquals(subjects(server), Vector("Your order 2026-1"))

intercept[IllegalStateException]:
  shop.transactions.transaction:
    shop.mailer.send(Mails.confirmation(order))
    throw new IllegalStateException("something failed")
assertEquals(server.messages.size, 1) // the second mail was never sent
```

## Joining the ORM's transaction

Most code runs in a transaction already. `transactions.of(session)` is the one its session runs, for everything that
takes a `Transaction`:

```scala src=guides/transaction/src/main/scala/guides/transaction/Shop.scala#join
def placeAll(numbers: Seq[String], email: String): Unit =
  db.session:
    val session = Session.current
    for number <- numbers do
      session.transaction:                  // the ORM's own transaction, as ever
        val order = Order()
        order.number.set(number)
        order.email.set(email)
        session.save(order)
        mailer.send(Mails.confirmation(order))(using transactions.of(session))
```

The same goes for a method the ORM's `@Transactional` wraps, and for a request's unit of work:

```scala src=guides/transaction/src/main/scala/guides/transaction/OrderDesk.scala#cdi
@reflect @Transactional @RequestScoped
class OrderDesk(
    current: CurrentSession,
    transactions: OrmTransactions,
    mailer: TransactionalMailer
):
  def place(order: Order): Unit =
    current.get.save(order)
    mailer.send(Mails.confirmation(order))(using transactions.of(current.get))
```

`OrmTransactions` and the mailer are application-wide objects; two producers make them beans.

`Transaction` is a parameter and is not bound to the thread. A method's type says that it takes part, and the code works
on Node.js, where one thread serves every request.

## After a failure or a crash

Once the commit has succeeded, the transaction is committed. A relay that is away does not throw: the caller could do
nothing about it, and would take the exception for a rollback. Instead the mail stays in the log, and recovery tries it
again.

```scala src=guides/transaction/src/main/scala/guides/transaction/Shop.scala#worker
/** Works at the start, then every 30 seconds, until `close()`. */
def start(): RecoveryWorker = RecoveryWorker(transactions.manager)
```

On Node.js the application calls `transactions.recover()` itself, once at the start and then from a timer. Several
processes may share one database: each takes different rows.

```scala src=guides/transaction/src/test/scala/guides/transaction/TransactionSuite.scala#later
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
```

| The relay | What becomes of the mail |
|---|---|
| takes it | done, and out of the log |
| cannot be reached, or answers 4xx | tried again after 1, 2, 4 … minutes, at most every 3 hours, always with the same `Message-ID`; parked after five days |
| refuses it (5xx, a wrong password) | parked |
| takes it for some recipients only (Mail's `sendPartial`) | parked, with the ones it refused |
| takes the text and never answers, or the process ends while it sends | parked: nobody knows whether it was delivered |

SMTP cannot promise "exactly once", so one side has to be chosen. By default no mail is ever sent twice on its own, and an
uncertain one waits for a person. `TransactionalMailer(client, resend = true)` sends it again instead, for mails where
twice is better than never.

## What waits for a person

A parked row stays in the log until somebody decides. `parked` lists them, with the reason; `retry` tries one again, and
`forget` gives it up.

```scala src=guides/transaction/src/test/scala/guides/transaction/TransactionSuite.scala#parked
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
```

`heuristic` says how the row differs from what was decided:

| `Heuristic` | Means |
|---|---|
| `RolledBack` | it did not happen, for certain |
| `Mixed` | a part of it did: some recipients were refused, and `error` names them |
| `Hazard` | it may or may not have happened |

A `TransactionListener` in the settings hears when a row is parked or delayed. The default one writes a line to the
standard error stream.

## A second database

A second PostgreSQL database takes part through the server's own two-phase commit, `PREPARE TRANSACTION`:

```scala src=guides/transaction/src/main/scala/guides/transaction/TwoDatabases.scala#two-imports
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.jdbc.JdbcSource
import com.anjunar.scalaee.transaction.orm.{OrmTransactions, PreparedSource}
```

```scala src=guides/transaction/src/main/scala/guides/transaction/TwoDatabases.scala#two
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
```

* The second server needs `max_prepared_transactions` above 0; PostgreSQL's default is 0. `check()` says so at the start.
* `node` names the process, the same after a restart. Recovery rolls back what its own node prepared and never decided. Two
  running processes must never share a name.
* A prepared transaction keeps its locks until it is finished, so an application with a second database must run recovery.
* A database that was only read is not prepared.
* Between the two commits a reader can see the one without the other. Two-phase commit makes the outcome the same, not the
  moment.
* SQLite can hold the log and decide, but it cannot be the second database, because it cannot prepare.

## Recipes

### Do not wait for the relay

By default the caller waits until the relay has answered. In the background the recovery sends, at once where a
`RecoveryWorker` runs:

```scala src=guides/transaction/src/main/scala/guides/transaction/Shop.scala#background
def background(smtp: SmtpClient): TransactionalMailer =
  TransactionalMailer(smtp, delivery = Delivery.Background)
```

### Something of your own

A `Resource` is a place transactions work on, and a `Participant` one piece of work in one transaction. This one writes
files that appear with the commit:

<details><summary>Imports</summary>

```scala src=guides/transaction/src/main/scala/guides/transaction/FileStore.scala#files-imports
import com.anjunar.scalaee.transaction.{Branch, Completion, Heuristic, Participant, Resource, Transaction, Vote}
```

</details>

```scala src=guides/transaction/src/main/scala/guides/transaction/FileStore.scala#files
/** Files that appear when their transaction commits, and never without it. */
final class FileStore(directory: Path, abandoned: FiniteDuration = 1.hour)
    extends Resource:
  def name       = "files"
  def repeatable = true     // to finish a file twice does no harm
  def hold       = 1.minute // longer than any attempt takes

  def write(file: String, bytes: Array[Byte])(using tx: Transaction): Unit =
    val prepared = s"$file.${tx.id}.prepared"
    tx.enlist(new Participant:
      def resource = FileStore.this
      def prepare() = // phase 1: on the disk, under a name nobody reads
        Files.write(directory.resolve(prepared), bytes, CREATE_NEW, WRITE, DSYNC)
        Vote.Commit(s"$file\n$prepared")
      def rollback() = Files.deleteIfExists(directory.resolve(prepared)): Unit
    )

  /** Phase 2, after the decision or after a crash. It knows only what the log kept. */
  def commit(branch: Branch): Completion =
    val Array(file, prepared) = branch.data.split("\n"): @unchecked
    if Files.exists(directory.resolve(prepared)) then // else an earlier attempt did it
      Files.move(directory.resolve(prepared), directory.resolve(file), ATOMIC_MOVE)
    if Files.exists(directory.resolve(file)) then Completion.Done
    else Completion.Failed(Heuristic.RolledBack, s"$prepared is gone")

  /** Removes what was prepared and never decided. It lists the files first and asks the
    * log then, so that it sees a decision made in between.
    */
  override def recover(logged: () => Set[String]): Int =
    val before = System.currentTimeMillis() - abandoned.toMillis
    val old = Using.resource(Files.list(directory))(_.iterator.asScala.toVector)
      .filter(_.toString.endsWith(".prepared"))
      .filter(Files.getLastModifiedTime(_).toMillis < before)
    if old.isEmpty then 0
    else
      val decided = logged().map(_.split("\n").last)
      old.filterNot(p => decided(p.getFileName.toString)).count(Files.deleteIfExists)
```

* `prepare` must leave everything behind that `commit` needs in another process. What it returns in `Vote.Commit` goes into
  the log. A participant with nothing to finish answers `Vote.ReadOnly`, one that cannot go on `Vote.Rollback(reason)`.
* `commit` answers `Done`, `Retry(reason)` or `Failed(heuristic, reason)`.
* `repeatable` says whether `commit` may run twice for one row. If not, an attempt that a crash cut off is parked and never
  repeated on its own.
* `recover` is for what is prepared outside the log. A resource that leaves nothing behind before the decision, as the
  mailer, does not need it.

Without a database there is `TransactionManager` with a log of its own. `MemoryLog` is for tests: it does not survive the
process.

```scala src=guides/transaction/src/test/scala/guides/transaction/TransactionSuite.scala#files-use
// with a database: OrmTransactions(db, Seq(mailer, files))
val manager = TransactionManager(new MemoryLog, Seq(files))
manager.transaction:
  files.write("invoice.pdf", Array[Byte](1, 2, 3))
  assert(!Files.exists(directory.resolve("invoice.pdf"))) // not before the commit
assert(Files.exists(directory.resolve("invoice.pdf")))
```

### Test it

The mail test kit's server plays the relay, with faults on purpose, and `TransactionSettings(clock = …)` moves the time to
the next attempt, as in [the example above](#after-a-failure-or-a-crash). `recover()` returns what it did.

```scala src=guides/transaction/src/test/scala/guides/transaction/TransactionSuite.scala#test-imports
import com.anjunar.scalaee.mail.testkit.{Fault, ServerConfig, Step, TestSmtpServer}
import com.anjunar.scalaee.transaction.{Heuristic, MemoryLog, Recovery}
import com.anjunar.scalaee.transaction.{TransactionListener, TransactionManager, TransactionSettings}
```

### Do something after the end

`beforeCompletion` runs before everyone prepares and may still save and send. `afterCommit`, `afterRollback` and
`afterCompletion` run once the outcome is known. `setRollbackOnly(reason)` makes sure that the transaction does not commit;
its caller gets a `RolledBack`.

## What differs from Jakarta EE

* **No thread binding.** A `Transaction` is a context parameter; there is no `UserTransaction`, no suspend and resume.
* **No exception after the commit.** Where JTA throws `HeuristicMixedException`, the row is parked and the listener hears of
  it.
* **No second log.** The application's database holds it, so there is no object store to back up beside it.
* **Mail takes part.** Jakarta Mail's `Transport` knows no transactions.
* **`Participant` and `Resource` instead of `XAResource`.** The one is the work of a transaction, the other the place that
  can finish it after a restart; recovery needs no separate registration.
* **Left out:** XA drivers, nested transactions, distributed transactions between services, and a log in files.

The reasons, and a comparison with Narayana part by part, are in the
[architecture document](https://github.com/anjunar/scala-ee-transaction/blob/master/docs/ARCHITECTURE.md).

<!-- pages: written by docsSync -->

---

[← Mail](../mail/index.md) · [Contents](../../SUMMARY.md) · [UI →](../ui/index.md)
