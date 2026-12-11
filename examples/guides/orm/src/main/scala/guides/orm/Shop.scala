package guides.orm

import java.util.UUID

import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.orm.validation.OrmValidation

// #database-imports
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.ddl.{DdlManager, MigrationOptions, MigrationPlan}
import com.anjunar.scalaee.orm.sqlite.Sqlite
import com.anjunar.scalaee.orm.sqlite.jdbc.SqliteJdbcSource
// #database-imports

object Shop:
  // #roots
  val roots = Seq(Reflection.of[Customer], Reflection.of[Product], Reflection.of[Order])
  // #roots

  // #database
  def open(file: java.nio.file.Path): Database =
    new Database(
      SqliteJdbcSource.file(file),         // PostgreSQL: new JdbcSource("jdbc:postgresql://localhost/shop")
      dialect   = Sqlite.dialect,          // PostgreSQL is the default
      validator = OrmValidation.validator(OrmValidation.factory().validator), // Validation before every save
      locales   = Seq("en", "de")          // the languages of @Localized members, the first is the default
    )
  // #database

  // #migrate
  /** Brings the schema to the mapping's: creates it, or plans and runs the changes since the last revision. */
  def migrate(db: Database, options: MigrationOptions = MigrationOptions()): MigrationPlan =
    new DdlManager(db, Sqlite.ddl).migrate(options, roots*) // PostgreSQL: new DdlManager(db)
  // #migrate

  // #add-line
  def addLine(orderId: UUID, productId: UUID, quantity: Int)(using s: Session): Order =
    val order = s.get[Order](orderId)  // one statement: the order's columns; its lines are not loaded
    val line  = OrderLine()
    line.product.set(Ref(productId))   // a reference by its id: no SQL
    line.quantity.set(quantity)
    order.lines.add(line)              // first access: one statement loads the lines
    s.save(order)                      // one statement, checked against the version that was loaded
    order
  // #add-line
