package guides.transaction

import com.anjunar.scalaee.cdi.context.RequestScoped
import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}
import com.anjunar.scalaee.orm.Database
import com.anjunar.scalaee.orm.cdi.{CurrentSession, Transactional}
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.transaction.mail.TransactionalMailer
import com.anjunar.scalaee.transaction.orm.OrmTransactions

// #cdi
@reflect @Transactional @RequestScoped
class OrderDesk(
    current: CurrentSession,
    transactions: OrmTransactions,
    mailer: TransactionalMailer
):
  def place(order: Order): Unit =
    current.get.save(order)
    mailer.send(Mails.confirmation(order))(using transactions.of(current.get))
// #cdi

/** The shop the beans are made from; the application sets it before it starts the container. */
object Running:
  var shop: Shop = null

@reflect @Singleton object Producers:
  @Produces @Singleton def transactions: OrmTransactions = Running.shop.transactions
  @Produces @Singleton def mailer: TransactionalMailer   = Running.shop.mailer
  @Produces @Singleton def database: Database            = Running.shop.transactions.db
