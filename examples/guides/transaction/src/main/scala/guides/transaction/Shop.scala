package guides.transaction

import com.anjunar.scalaee.mail.{Body, Mail, Mailbox}
import com.anjunar.scalaee.orm.ddl.DdlManager
import com.anjunar.scalaee.orm.sqlite.Sqlite
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.reflection.Reflection

// #imports
import com.anjunar.scalaee.mail.smtp.SmtpClient
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.transaction.{RecoveryWorker, TransactionSettings}
import com.anjunar.scalaee.transaction.mail.{Delivery, TransactionalMailer}
import com.anjunar.scalaee.transaction.orm.{LoggedBranch, OrmTransactions}
// #imports

@Table("orders")
final class Order extends Root:
  val number = Property("")
  val email  = Property("")

final class AuditEntry extends Root:
  val text = Property("")

object Mails:
  def confirmation(order: Order): Mail =
    Mail(
      from    = Mailbox("Shop", "shop@example.org"),
      to      = Seq(Mailbox(order.email.get)),
      subject = s"Your order ${order.number.get}",
      body    = Body.text("Thank you.")
    )

// #shop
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
// #shop

  // #worker
  /** Works at the start, then every 30 seconds, until `close()`. */
  def start(): RecoveryWorker = RecoveryWorker(transactions.manager)
  // #worker

  // #join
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
  // #join

// #background
def background(smtp: SmtpClient): TransactionalMailer =
  TransactionalMailer(smtp, delivery = Delivery.Background)
// #background
