# ORM

Scala EE ORM persists aggregates of `Property`-based classes in PostgreSQL and SQLite. Every save, delete, and query
executes in a single SQL statement, and the same direct-style `Session` runs across HotSpot, GraalVM native images,
Node.js (Wasm + JSPI), and even in a browser worker over SQLite.

## What it is for

ORM manages an application's persistent domain: aggregate roots, the child entities they own, and typed references
between roots. Table schemas derive directly from your Scala classes, schema evolution runs through the built-in DDL
manager, and `@Localized` properties handle multi-language content inside a single column.

It takes the place of Jakarta Persistence (Hibernate ORM) alongside `hibernate-ddl-manager` and `hibernate-i18n`. Rather
than porting JPA's persistence context, it removes runtime proxies, implicit flushes, `merge`, and cascade matrices
altogether:

* **Aggregates are the consistency boundary.** A `Root` and every entity it owns save, version, and delete atomically
  together. Containment in a `ListProperty` or `SetProperty` declares ownership automatically — zero cascade flags.
* **Explicit writes only.** Closing a session writes nothing. Calling `save` diffs the aggregate against its loaded
  snapshot and emits a single version-guarded SQL statement with the exact delta.
* **Batched lazy loading without proxies.** Collections and `Ref` references fetch on first access in configurable
  chunks (`@BatchSize`), powered directly by `Property` hooks rather than bytecode subclasses.
* **Compiler-checked Scala queries.** Predicates and projections capture typed lambdas over your model using the exact
  same paths shared by Property and JSON Mapper.

| Database | JVM | Native image | Node.js | Browser |
|---|---|---|---|---|
| PostgreSQL | pgJDBC (`scala-ee-orm-jdbc`) | yes | node-postgres (`scala-ee-orm-node`) | no |
| SQLite | sqlite-jdbc (`scala-ee-orm-sqlite-jdbc`) | yes | `node:sqlite` (`scala-ee-orm-sqlite-node`) | a worker with OPFS (`scala-ee-orm-sqlite-browser`) |

The examples of this guide run on SQLite, so they need no database server. Apart from the source and the dialect,
the code is the same on PostgreSQL.

## The build

```sbt src=guides/project/plugins.sbt#orm-plugin
addSbtPlugin("com.anjunar" % "sbt-scala-ee-orm" % "1.1.0")
```

```sbt src=guides/build.sbt#orm
lazy val orm = project
  .in(file("orm"))
  .enablePlugins(ScalaEeReflectionPlugin, ScalaEeOrmPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // Root and Entity carry @reflect, so every entity is described
    ormRoots        := Seq("Customer", "Product", "Order").map("guides.orm." + _), // for ormValidate; by default every Root
    libraryDependencies ++= Seq(
      ee("scala-ee-orm-core"),         // Database, Session, the mapping and the query language
      ee("scala-ee-orm-sqlite-jdbc"),  // SQLite on the JVM; PostgreSQL is scala-ee-orm-jdbc
      ee("scala-ee-orm-ddl"),          // the DDL manager: migrations with a history
      ee("scala-ee-orm-validation"),   // Scala EE Validation before every save
      munit
    )
  )
```

The ORM's plugin adds `ormValidate`, which checks the mapping at build time without a database, and `ormVerify` and
`ormMigrationPreview`, which compare it with one (`ormVerifyUrl`). From [1.2](../../start/next.md) on `ormValidate` runs
before the tests, `run` and `package` by itself; in 1.1 a build asks for it with
`ormValidateOn := Set("test", "package")`.

On PostgreSQL 1.1.0 needs version 19. From 1.2 on, which is not released yet, 15 and later are enough.

| Artifact | What it adds |
|---|---|
| `scala-ee-orm-api` | `Root`, `Entity`, `Ref`, `Deferred`, the annotations, the query language's expressions, the errors |
| `scala-ee-orm-core` | `Database`, `Session`, the mapping, statements and the query compiler |
| `scala-ee-orm-jdbc`, `-node` | PostgreSQL on the JVM and on Node.js |
| `scala-ee-orm-sqlite`, `-sqlite-jdbc`, `-sqlite-node`, `-sqlite-browser` | SQLite: the dialect, and its sources on each platform |
| `scala-ee-orm-schema`, `-ddl` | the schema model and its comparison; the DDL manager |
| `scala-ee-orm-validation` | Scala EE Validation before every save |
| `scala-ee-orm-cdi` | the request's session as a bean, `@Transactional` |
| `scala-ee-orm-servlet`, `-rs`, `-rs-json` | a unit of work per request, on a servlet or a REST application; entities loaded by id in REST |
| `scala-ee-orm-json-mapper`, `-policy` | the JSON mapper over a session; the Property Policy's facts from the database |

## The model

```scala src=guides/orm/src/main/scala/guides/orm/Model.scala#imports
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.property.{ListProperty, Property, SetProperty}
```

```scala src=guides/orm/src/main/scala/guides/orm/Model.scala#model
/** A root: its own table, with `id` and `version` from `Root`. */
final class Customer extends Root:
  @NotBlank val name = Property("")
  @Unique @Email val email = Property("")

final class Product extends Root:
  @Localized val name = Property("")          // one text per language, in one column
  val price           = Property(BigDecimal(0))

enum OrderStatus:
  case Open, Shipped, Cancelled

@Table("orders")
final class Order extends Root:
  @Required val customer   = Property(Ref.empty[Customer]) // another aggregate: only its id is stored
  val status               = Property(OrderStatus.Open)
  val note                 = Property(Option.empty[String]) // a nullable column
  val tags                 = SetProperty[String]()         // values: an array column
  @BatchSize(16) val lines = ListProperty[OrderLine]()      // owned: saved, loaded and deleted with the order
  @Generated val createdAt = Property(Instant.EPOCH)        // filled by the database, read back by the save

/** An owned entity: lives and dies with its order. */
final class OrderLine extends Entity:
  @Owner val order        = Property[Option[Order]](None) // the way back to the owner, kept by the ORM
  @Required val product   = Property(Ref.empty[Product])
  @Positive val quantity  = Property(1)
```

There are three kinds of class:

| Kind | Declared as | Stored in | Identity | Version |
|---|---|---|---|---|
| Root | `extends Root` | its own table | `id` | `version`, which guards the whole aggregate |
| Owned entity | `extends Entity`, held by its owner | its own table, with a foreign key to the owner, deleted with it | `id` | none: a change raises the root's |
| Value | a type with a codec, or an `@Embedded` class | columns of the owner | none | none |

The type of a member says what a JPA mapping says with annotations:

| Member | Column |
|---|---|
| `Property[String]`, numbers, `Boolean`, `UUID`, `BigDecimal`, date and time types | the matching type, `NOT NULL` |
| `Property[Option[T]]` | the same, nullable |
| `Property[E]` of a Scala `enum` | `text` with a check of the cases |
| `Property(Ref.empty[R])` | the foreign key `<member>_id`; the target is never written |
| `ListProperty[E]`, `SetProperty[E]`, `Property[Option[E]]` of an entity | owned rows in the entity's table |
| `ListProperty[V]`, `SetProperty[V]` of values | an array column |
| `SetProperty[Ref[R]]`, `ListProperty[Ref[R]]` | a link table of the aggregate |
| `Property[Deferred[T]]` | a column read only when it is asked for |
| a `computed` value, a `@Transient` member | nothing |

Ids are UUID version 7, assigned when the object is made, so a whole graph has its keys before it is saved. A root's
`version` is -1 until its first save.

Annotations exist to deviate or to add what a type cannot say: `@Table`, `@Column`, `@Required`, `@Unique`, `@Index`,
`@Generated`, `@Embedded`, `@JsonColumn`, `@Convert`, `@Transient`, `@JoinTable`, `@OrderColumn`, `@OrderBy`,
`@BatchSize`, `@Localized`, `@Discriminator`, `@TenantScoped`, `@SchemaId` and `@Owner`. Names are the snake case of
the class and member names.

## The database and the session

```scala src=guides/orm/src/main/scala/guides/orm/Shop.scala#database-imports
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.ddl.{DdlManager, MigrationOptions, MigrationPlan}
import com.anjunar.scalaee.orm.sqlite.Sqlite
import com.anjunar.scalaee.orm.sqlite.jdbc.SqliteJdbcSource
```

```scala src=guides/orm/src/main/scala/guides/orm/Shop.scala#database
def open(file: java.nio.file.Path): Database =
  new Database(
    SqliteJdbcSource.file(file),         // PostgreSQL: new JdbcSource("jdbc:postgresql://localhost/shop")
    dialect   = Sqlite.dialect,          // PostgreSQL is the default
    validator = OrmValidation.validator(OrmValidation.factory().validator), // Validation before every save
    locales   = Seq("en", "de")          // the languages of @Localized members, the first is the default
  )
```

A `Database` lives as long as the application: the mapping, the statement texts, the connection source. A session
lives as long as a request or a job step. It holds no connection between operations: each operation leases one for
its statement, and a transaction keeps one.

`db.session { … }` gives the code inside a `Session`, which `Session.current` or a `(using Session)` parameter reach.
Within a session there is one instance per root and id.

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#test-imports
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.ddl.{Backfill, DdlManager, Fill, MigrationOptions, MigrationRefused, MigrationStatus}
import com.anjunar.scalaee.orm.sqlite.Sqlite
```

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#save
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
```

## Loading and saving

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#load
db.session:
  val s     = Session.current
  val again = s.get[Order](order.id.get)   // the order's columns; the lines are not loaded yet
  assertEquals(again.version.get, 0L)
  assertEquals(again.lines.size, 1)        // first access: the lines load
  assertEquals(again.customer.get.get.name.get, "Ada") // a reference loads its target on access
  Shop.addLine(again.id.get, tea.id.get, 3)
  assertEquals(again.version.get, 1L)      // the same instance: one per id in a session
```

```scala src=guides/orm/src/main/scala/guides/orm/Shop.scala#add-line
def addLine(orderId: UUID, productId: UUID, quantity: Int)(using s: Session): Order =
  val order = s.get[Order](orderId)  // one statement: the order's columns; its lines are not loaded
  val line  = OrderLine()
  line.product.set(Ref(productId))   // a reference by its id: no SQL
  line.quantity.set(quantity)
  order.lines.add(line)              // first access: one statement loads the lines
  s.save(order)                      // one statement, checked against the version that was loaded
  order
```

* `find[T](id)` gives an `Option`, `get[T](id)` the root or `NotFound`. Both read the root's columns, its value arrays
  and its owned to-one entities. Owned collections and references start not loaded.
* The first read or write of a collection loads it whole, with one statement. `@BatchSize(16)` on the member makes
  that statement load the same collection for up to 16 roots of the session at once. `session.load(order, _.lines)`
  loads ahead of use, for code that must not load later.
* After the session is closed, a collection that was never loaded fails with `NotLoaded`, naming the member.
* `save` validates the aggregate, compares it with what was loaded, and sends one statement for the root and every
  owned row that is new, changed, moved or gone. Nothing changed, nothing sent. `saveAll` saves roots of one type in
  one statement; `saveChanges` returns what it wrote, member by member, for events and audit trails.

`db.developmentMode(println)` reports, when a session closes, every root it changed and never saved: the one habit a
flush-based code base has to unlearn.

## Versions and conflicts

The version a root was loaded with is the one its save expects. A second writer that loaded the same version loses:

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#stale
val first  = db.session(Session.current.get[Order](order.id.get))
val second = db.session(Session.current.get[Order](order.id.get))
first.note.set(Some("leave at the door"))
db.session(Session.current.save(first))    // version 0 to 1
second.status.set(OrderStatus.Cancelled)
intercept[StaleAggregate](db.session(Session.current.save(second))) // it was loaded at version 0
```

`s.retrying(3) { … }` runs a load, change and save block again after a `StaleAggregate`, for blocks without other
effects. A JSON document that carries the client's version extends the same check over the user's think time; with
the JSON mapper, the ORM's `OrmJson.configure(builder)` declares it.

## Owned entities and their owner

An owned entity may point back at its owner with `@Owner`. The ORM keeps the pointer: it is set when the entity is
added, and cleared when it is removed. It is no column and never part of a save.

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#owner
val loaded = s.get[Order](order.id.get)
val line   = OrderLine()
line.product.set(Ref.of(tea))
loaded.lines.add(line)
assert(line.order.get.contains(loaded))  // set on add, None again on remove
```

There are no other inverse members: the orders of a customer are a query, not a collection of the customer.

## Queries

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#query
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
```

* `where`, `orderBy`, `limit`, `offset`, then `list`, `one`, `option`, `count` or `exists`. A query of roots gives whole
  aggregates; their collections load on access.
* A path follows a reference with `.get.get`, as in `o.customer.get.get.name`; `exists(o.lines.each.quantity >= 2)`
  asks about owned rows.
* `join` along a reference gives two sources; `select` with `.col` and `tuple` gives rows instead of entities;
  `groupBy`, `count`, `sum` and the other aggregates work on them.
* `page(n)` pages by key on the query's order; the next page starts after the last row of the previous one.
* `s.update[T].set(…).where(…).execute()` and `s.deleteWhere[T](…)` change many rows in one statement and raise the
  roots' versions.
* Text, dates, subqueries (`existsIn`), `coalesce`, `when` and locks (`forUpdate`, `skipLocked`) are expressions of the
  language too. `sql"…"` with bound parameters remains for what the language cannot say yet; an application that
  needs it has found a gap worth reporting.

## Validation

With `scala-ee-orm-validation` the [Validation](../validation/index.md) constraints of the root and what it owns are
checked before every save, and a violation sends nothing:

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#validation
val nobody = Customer()                   // a blank name and email
intercept[ConstraintViolationException](s.save(nobody))
assertEquals(s.find[Customer](nobody.id.get), None) // nothing was written
```

References are not followed: another aggregate is validated when it is saved. An empty `Ref` counts as absent, so
`@NotNull` refuses it.

## Deleting

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#delete
intercept[StillReferenced](s.delete(ada)) // an order still points at her
s.delete(order)                           // its lines go with it
s.delete(ada)
```

A delete is guarded by the version, as a save is. The owned rows go with the root by the database's cascade. A
reference from another aggregate stops it with `StillReferenced`, which names the referencing member.

## Transactions

Most work needs no transaction: every save is atomic on its own. A transaction is for several aggregates that must
change together, a pessimistic lock, or several loads that must see one state.

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#transaction
val coffee = Product()
coffee.name.set("Coffee")
intercept[IllegalStateException]:
  s.transaction:
    s.save(coffee)
    throw new IllegalStateException("something failed") // rolls back the save
assertEquals(coffee.version.get, -1L)                                         // new again: a later save inserts it
assertEquals(db.session(Session.current.find[Product](coffee.id.get)), None) // not in the database
```

In a transaction, `s.get[Account](id, LockWait.Wait)` locks the root's row before it loads; `query.forUpdate` with
`skipLocked` takes the next free job. A failed statement marks the transaction rollback-only. On SQLite a writing
transaction holds the database's write lock.

A transaction ends at the database. What has to happen with it elsewhere, a mail or a change in a second database, is
the subject of [Transaction](../transaction/index.md).

## Live queries

> [!IMPORTANT]
> New in 1.2, which is not released yet. [What 1.2 brings](../../start/next.md) says how to try it.

`live` runs its body now, and again after each commit that changed something of what the body read, until its answer, a
`LiveQuery`, is closed:

```scala src=next/server/src/main/scala/next/LiveQueries.scala#live
val open = database.live:                    // runs now, and after each commit that changed what it read
  val tasks = Session.current.query[Task].orderBy(_.id.asc).list
  show(tasks.map(_.title.get))
```

Nothing in the body says what it depends on. It is an ordinary piece of code in a read-only session of its own, and the
session notes what it reads: an aggregate read by its id counts by that id, every other query by the tables it names. So a
page that shows one order sleeps through the changes of all others, and a list runs again for each change of its table. It
makes no difference who committed, a `save`, a bulk statement, `execute` or a cascade, as long as it was this process.

* The body never runs on the caller's thread and never twice at the same time. The last run always began after the last
  commit.
* After a run the query rests for 50 ms, so a hundred commits in a row are a few runs. A body is told how things are, not
  what happened.
* Four live queries of a database run at a time and the others wait, so that they leave connections for the requests.
  `db.liveSettings` has both numbers.
* It only reads: `save` and the bulk statements are refused in it. One that throws is reported and runs again later.
* `db.liveIn(SessionScope(tenant = Some(t)))` does the same for a tenant, which changes of the others do not wake.

What it is for is a page that shows the result: a [live model](../websocket/index.md#a-model-from-the-database) or a page of
[Scala EE Remote](../ui/remote.md#a-page-that-hears-of-changes). `Database.onChange` tells of each commit as a `DataChange`, for a
cache for instance.

### Several servers

A process hears its own commits only. On PostgreSQL a relay tells the other servers of the application, with `LISTEN` and
`NOTIFY`:

```scala src=next/server/src/main/scala/next/LiveQueries.scala#relay
ChangeRelay(database, source)                // on each server, for as long as it runs
```

It sends the names of tables and ids, no values, after the commit. It needs a connection of its own that reaches the server
itself: PgBouncer's transaction mode does not carry a `LISTEN`. For anything else that changes the data, `db.changed(…)` puts
in what it did.

## Texts in several languages

A member marked `@Localized` keeps one text per language in one column. The session's locale decides which text it
reads and writes; a read falls back to `en`, then to a language the value has, so a value in one language is never
empty.

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#localized
db.sessionIn(SessionScope(locale = Some("de"))):
  val s       = Session.current
  val product = s.get[Product](tea.id.get)
  assertEquals(product.name.get, "Tea")     // no German text yet: English
  product.name.set("Tee")                   // writes the German text, keeps the English one
  s.save(product)
  assertEquals(s.translations(product).texts(_.name), Map("en" -> "Tea", "de" -> "Tee"))
db.session(assertEquals(Session.current.get[Product](tea.id.get).name.get, "Tea")) // the first locale, en
```

`session.translations(entity)` is the editor of all languages at once: `texts`, `get`, `set` and `remove` by member and
locale. Queries ask about languages too: `locales`, `translations`, `inSomeLocale`. `@Localized(indexed = true)` adds
an index per locale for search.

This replaces `hibernate-i18n`, which kept a translation table per entity. Its rows move into the localized columns
once, with a hook of the DDL manager, `I18nMigration.fromHibernateI18n(id, table, columns)`, in the revision that
adds the localized members.

## Schema migrations

The DDL manager keeps the schema in step with the classes. Its history table, `orm_schema_history`, records each
revision with its model, a fingerprint chained to the revision before, and the statements it ran.

```scala src=guides/orm/src/main/scala/guides/orm/Shop.scala#migrate
/** Brings the schema to the mapping's: creates it, or plans and runs the changes since the last revision. */
def migrate(db: Database, options: MigrationOptions = MigrationOptions()): MigrationPlan =
  new DdlManager(db, Sqlite.ddl).migrate(options, roots*) // PostgreSQL: new DdlManager(db)
```

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#migrate-use
val again = Shop.migrate(db)                 // the first call, in beforeEach, created revision 1
assertEquals((again.status, again.revision), (MigrationStatus.NoChange, 1))
```

Each change has a risk. Safe and locking changes run; a destructive one needs an approval, and a new `NOT NULL`
column of a table with rows needs a value for those rows. A refused migration changes nothing. Here a table's second
release renames a column, adds one and drops one:

```scala src=guides/orm/src/main/scala/guides/orm/Revisions.scala#revision-1
@Table("member") @SchemaId("member")
final class MemberV1 extends Root:
  @SchemaId("member.name") val name = Property("")
  val note                          = Property(Option.empty[String])
```

```scala src=guides/orm/src/main/scala/guides/orm/Revisions.scala#revision-2
@Table("member") @SchemaId("member")
final class MemberV2 extends Root:
  @SchemaId("member.name") val fullName = Property("") // renamed: the stable id says it is the same column
  val nickname                          = Property("") // new, and NOT NULL: the rows need a value
  // note is gone: dropping it needs an approval
```

```scala src=guides/orm/src/test/scala/guides/orm/OrmSuite.scala#ddl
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
```

* Stable `@SchemaId` identifiers on classes and members let the DDL manager distinguish a rename from a destructive
  drop-and-add.
* Type changes are widenings only, `integer` to `bigint` for instance. Anything else is a manual migration, accepted
  afterwards by its target fingerprint (`acceptManualMigration`), or a hook that converts the values.
* `Backfill` gives a column a literal, another column, `coalesce` or `concat` of them. A `Hook` runs code of the
  application inside the migration's transaction, once per database. Both are recorded with a checksum: a changed one
  needs a new id.
* `preview` shows what `migrate` would do, without a lock and without a change; `ormMigrationPreview` does the same from
  sbt. `adoptExisting` records an existing schema as revision 1, `adoptLive()` the schema Hibernate left. Before each
  migration the live database is compared with the last revision, and a difference blocks it.
* On SQLite, a change `ALTER TABLE` cannot make rebuilds the table in the same transaction. In a browser,
  `discardIfBlocked` treats the data as a cache: an unapproved change drops and recreates the tables instead of failing
  the start.

This replaces `hibernate-ddl-manager`: the same history, risks, approvals and backfills, for PostgreSQL and SQLite, on
every platform.

## Recipes

### A session per request

`scala-ee-orm-servlet`'s `OrmFilter` opens a session for each request and closes it when the request ends, also when it
waits. In a REST application, `scala-ee-orm-rs`'s `OrmUnitOfWork` does the same with a transaction that commits before
the response is written; `-rs-json`'s `OrmEntityLoader` gives the [JAX-RS guide's](../jax-rs/index.md) entity
parameters from the session, and `OrmVersionCheck` answers a stale document with 409. With CDI, `CurrentSession` is the
request's session, and `@Transactional` wraps a method in a transaction.

### Run code before a save or after a load

An entity mixes in `BeforeSave`, `BeforeDelete` or `AfterLoad`, one method each. What `beforeSave` sets is validated
and written with the rest; an unchanged aggregate gets no call.

### Separate tenants

`@TenantScoped` on a root gives every table of the aggregate a `tenant` column, and `db.sessionIn(SessionScope(tenant
= Some(t)))` restricts every statement of the session to it. Foreign keys between tenant tables include the tenant, so
a reference across tenants cannot be stored.

### Keep a large value out of every load

`Property[Deferred[Array[Byte]]]` is read only when `get` is called on it, as `Ref` reads its target.

### Run it in a browser

`BrowserSqlite.open` gives a SQLite database in a Web Worker, stored in the origin's private file system; the session
and the queries are the same as on the server.

## What differs from Jakarta EE

* **No persistence context or implicit flush.** Nothing writes on commit unless you explicitly call `save`. Entities
  loaded in one session can be saved in another — there is no detached state and no `merge`.
* **Zero runtime proxies.** Cross-aggregate references are typed `Ref[R]` values holding an ID; collections are
  self-loading `Property` holders. Nothing is subclassed at run time, eliminating native-image reflection config.
* **Aggregate boundaries replace cascade flags.** Owned children persist and delete atomically with their `Root`;
  references to external roots never cascade writes.
* **Single-statement aggregate writes.** One SQL statement guarded by the root's version replaces per-row updates and
  scattered per-entity version checks.
* **Typed Scala queries.** Lambdas directly over domain classes replace JPQL strings and generated metamodel classes.
* **Batteries included for real deployments.** Schema history, risk-checked DDL migrations, `@TenantScoped` row
  isolation, and `@Localized` columns ship built in — replacing Flyway/Liquibase, manual tenant filters, and external
  i18n libraries.
* **Intentionally omitted:** second-level cache, JPQL, joined and table-per-class inheritance (single-table inheritance
  is supported), and databases other than PostgreSQL and SQLite.

<!-- pages: written by docsSync -->

---

[← JAX-RS](../jax-rs/index.md) · [Contents](../../SUMMARY.md) · [Security →](../security/index.md)
