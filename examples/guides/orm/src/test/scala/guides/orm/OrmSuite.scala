package guides.orm

import java.nio.file.{Files, Path}

import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.validation.ConstraintViolationException

// #test-imports
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.ddl.{Backfill, DdlManager, Fill, MigrationOptions, MigrationRefused, MigrationStatus}
import com.anjunar.scalaee.orm.sqlite.Sqlite
// #test-imports

class OrmSuite extends munit.FunSuite:

  private var db: Database = null

  /** A database of its own, in a new file. */
  private def fresh(name: String): Database =
    val dir = Path.of("target", "orm-guide")
    Files.createDirectories(dir)
    val file = dir.resolve(name.filter(_.isLetterOrDigit) + ".db")
    for suffix <- Seq("", "-wal", "-shm") do Files.deleteIfExists(Path.of(file.toString + suffix))
    Shop.open(file)

  override def beforeEach(context: BeforeEach): Unit =
    db = fresh(context.test.name)
    Shop.migrate(db)

  /** A customer, a product and an order with one line. */
  private def shop(): (Customer, Product, Order) = db.session:
    val s = Session.current
    // #save
    val ada = Customer()
    ada.name.set("Ada")
    ada.email.set("ada@example.com")
    s.save(ada)                         // insert: the id was assigned when the object was made

    val tea = Product()
    tea.name.set("Tea")
    tea.price.set(BigDecimal("4.50"))
    s.save(tea)

    val order = Order()
    order.customer.set(Ref.of(ada))
    val line = OrderLine()
    line.product.set(Ref.of(tea))
    line.quantity.set(2)
    order.lines.add(line)
    s.save(order)                       // one statement: the order and its line
    // #save
    (ada, tea, order)

  test("the schema is created, then unchanged"):
    // #migrate-use
    val again = Shop.migrate(db)                 // the first call, in beforeEach, created revision 1
    assertEquals((again.status, again.revision), (MigrationStatus.NoChange, 1))
    // #migrate-use

  test("save, load, change"):
    val (_, tea, order) = shop()
    // #load
    db.session:
      val s     = Session.current
      val again = s.get[Order](order.id.get)   // the order's columns; the lines are not loaded yet
      assertEquals(again.version.get, 0L)
      assertEquals(again.lines.size, 1)        // first access: the lines load
      assertEquals(again.customer.get.get.name.get, "Ada") // a reference loads its target on access
      Shop.addLine(again.id.get, tea.id.get, 3)
      assertEquals(again.version.get, 1L)      // the same instance: one per id in a session
    // #load
      assert(again.createdAt.get.isAfter(java.time.Instant.EPOCH))

  test("the owner pointer"):
    val (_, tea, order) = shop()
    db.session:
      val s = Session.current
      // #owner
      val loaded = s.get[Order](order.id.get)
      val line   = OrderLine()
      line.product.set(Ref.of(tea))
      loaded.lines.add(line)
      assert(line.order.get.contains(loaded))  // set on add, None again on remove
      // #owner

  test("a stale save"):
    val (_, _, order) = shop()
    // #stale
    val first  = db.session(Session.current.get[Order](order.id.get))
    val second = db.session(Session.current.get[Order](order.id.get))
    first.note.set(Some("leave at the door"))
    db.session(Session.current.save(first))    // version 0 to 1
    second.status.set(OrderStatus.Cancelled)
    intercept[StaleAggregate](db.session(Session.current.save(second))) // it was loaded at version 0
    // #stale

  test("queries"):
    val (ada, tea, _) = shop()
    db.session:
      val s = Session.current
      // #query
      val open = s.query[Order]
        .where(o => o.status === OrderStatus.Open && o.customer.get.get.name.like("A%"))
        .orderBy(o => o.createdAt.desc)
        .limit(20)
        .list                                  // whole aggregates

      val large = s.query[Order].where(o => exists(o.lines.each.quantity >= 2)).count

      val perCustomer: Vector[(String, Long)] = s.query[Order] // rows, not entities
        .join(o => o.customer)
        .select((o, c) => tuple(c.name.col, count))
        .groupBy((o, c) => c.name.col)
        .list
      // #query
      assertEquals(open.size, 1)
      assertEquals(large, 1L)
      assertEquals(perCustomer, Vector(("Ada", 1L)))

  test("validation before any SQL"):
    db.session:
      val s = Session.current
      // #validation
      val nobody = Customer()                   // a blank name and email
      intercept[ConstraintViolationException](s.save(nobody))
      assertEquals(s.find[Customer](nobody.id.get), None) // nothing was written
      // #validation

  test("a referenced root cannot be deleted"):
    val (ada, _, order) = shop()
    db.session:
      val s = Session.current
      // #delete
      intercept[StillReferenced](s.delete(ada)) // an order still points at her
      s.delete(order)                           // its lines go with it
      s.delete(ada)
      // #delete

  test("transactions"):
    val (ada, tea, _) = shop()
    db.session:
      val s = Session.current
      // #transaction
      val coffee = Product()
      coffee.name.set("Coffee")
      intercept[IllegalStateException]:
        s.transaction:
          s.save(coffee)
          throw new IllegalStateException("something failed") // rolls back the save
      assertEquals(coffee.version.get, -1L)                                         // new again: a later save inserts it
      assertEquals(db.session(Session.current.find[Product](coffee.id.get)), None) // not in the database
      // #transaction

  test("texts in several languages"):
    val (_, tea, _) = shop()
    // #localized
    db.sessionIn(SessionScope(locale = Some("de"))):
      val s       = Session.current
      val product = s.get[Product](tea.id.get)
      assertEquals(product.name.get, "Tea")     // no German text yet: English
      product.name.set("Tee")                   // writes the German text, keeps the English one
      s.save(product)
      assertEquals(s.translations(product).texts(_.name), Map("en" -> "Tea", "de" -> "Tee"))
    db.session(assertEquals(Session.current.get[Product](tea.id.get).name.get, "Tea")) // the first locale, en
    // #localized

  test("a migration with an approval and a backfill"):
    val other = fresh("members")
    // #ddl
    val manager = new DdlManager(other, Sqlite.ddl)
    assertEquals(manager.migrate(Reflection.of[MemberV1]).status, MigrationStatus.Created)
    other.session:
      val ada = MemberV1()
      ada.name.set("Ada Lovelace")
      Session.current.save(ada)

    val refused = intercept[MigrationRefused](manager.migrate(Reflection.of[MemberV2])) // nothing was changed
    assert(refused.plan.blockers.exists(_.contains("drop:member.note")))

    val options = MigrationOptions(
      approvals = Set("drop:member.note"),
      backfills = Seq(Backfill("member-nickname", "member", "nickname", Fill.column("full_name")))
    )
    val plan = manager.migrate(options, Reflection.of[MemberV2]) // one transaction: DDL, backfill, history
    assertEquals(plan.toString.linesIterator.toVector, Vector( // each change with its risk
      "Migrated, revision 2",
      "  Locking rename column member.name to full_name",
      "  Safe add column member.nickname text not null",
      "  Destructive drop column member.note",
      "  STEP backfill member-nickname"
    ))
    other.session:
      val ada = Session.current.query[MemberV2].one
      assertEquals((ada.fullName.get, ada.nickname.get), ("Ada Lovelace", "Ada Lovelace"))
    // #ddl
