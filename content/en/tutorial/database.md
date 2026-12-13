# 2. The database

The blog persists every aggregate root in PostgreSQL through Scala EE ORM without hand-written SQL: `DdlManager`
evolves the schema from your classes, per-request sessions manage transactions, and typed Scala queries express filters,
subqueries, and sorting.

## The database as a bean

The server is a CDI application. The database is a bean its producer makes once, and the schema is brought up to date
before the bean is handed out:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/Producers.scala#database
def database(config: ServerConfig): Database =
  val database = new Database(DatabaseSource.open(config.databaseUrl, config.databasePool))
  try
    Schema.migrate(database)
    database
  catch
    case error: Throwable =>
      database.source.close()
      throw error
```

`DatabaseSource.open` is one of the few things that differ per platform (chapter 9): node-postgres on Node.js, pgJDBC
on the JVM. Everything above it, the session, the queries and the schema manager, is the same code on both.

## The schema

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/Producers.scala#schema
object Schema:

  def roots: Seq[ClassDescriptor[?]] = Reflection.registry
    .subtypesOf[Root]
    .filter(root => root.kind == ClassKind.Class && !root.modifiers.isAbstract)
    .sortBy(_.name)

  def migrate(database: Database): Unit =
    val approvals = ServerConfig.env("BLOG_SCHEMA_APPROVALS").toSet.flatMap(_.split(',').map(_.trim).filter(_.nonEmpty))
    val all       = roots
    val plan      = new DdlManager(database).migrate(MigrationOptions(approvals = approvals), all*)
    if plan.status == MigrationStatus.NoChange then println(s"Schema of ${all.size} roots: revision ${plan.revision}, unchanged")
    else println(s"Schema of ${all.size} roots: revision ${plan.revision}, ${plan.status}, ${plan.statements.size} statement(s)")
```

* The roots are every class of the model that extends `Root`, as Reflection's registry lists them. A new root is a new
  table at the next start, without a list to keep.
* `DdlManager.migrate` compares the model with the database and changes the database: tables, columns, keys, join
  tables. It records each revision.
* A change that would lose data, a dropped column for instance, is refused until it is approved by name, here through
  `BLOG_SCHEMA_APPROVALS`. Renames are recognized by `@SchemaId` (chapter 1), so renaming a member keeps its data.
* `ormMigrationPreview` of the ORM's sbt plug-in shows the same plan against a database before a deployment; the
  [ORM guide](../guides/orm/index.md#schema-migrations) has the details.

## A session per request

Every REST request runs in a unit of work: one session and one transaction, committed before the answer is written.

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/Rest.scala#unit-of-work
/** One unit of work per request: a read-only transaction for GET, a writing one for the other methods, committed
  * before the answer is written.
  */
@Provider
@Priority(OrmRest.Priority)
class RequestUnit @Inject() (database: Database, scopes: SessionScopes) extends ContainerRequestFilter, RequestCompletion:

  private val unit = OrmUnitOfWork(database, _ => scopes.current, OrmRest.modeOf)

  override def filter(requestContext: ContainerRequestContext): Unit = unit.filter(requestContext)

  override def beforeWrite(requestContext: ContainerRequestContext, responseContext: ContainerResponseContext): Unit =
    unit.beforeWrite(requestContext, responseContext)

  override def afterCompletion(requestContext: ContainerRequestContext, failure: Option[Throwable]): Unit =
    unit.afterCompletion(requestContext, failure)
```

`OrmRest.modeOf` chooses a read-only transaction for `GET` and a writing one for the other methods. A resource gets the
request's session from the bean `CurrentSession`, as chapter 3 shows. When the resource throws, the transaction is
rolled back and nothing of the request is stored.

Outside a request the application opens a session itself. The first administrator is created at the start so:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/Bootstrap.scala#bootstrap
container.select[Database].get.session {
  val session = Session.current
  if session.query[Account].where(_.email === email).option.isEmpty then
    val account = new Account
    account.email.set(email)
    account.role.set(AccountRole.ADMIN)
    account.displayName.set(Some("Administrator"))
    account.passwordHash.set(PasswordHash.create(password))
    session.save(account)
    println(s"Created the administrator $email")
}
```

`database.session { … }` runs its block in a transaction; `Session.current` is that session inside the block.
`session.save` inserts a new root and updates a loaded one, in one statement each.

## Queries

The public list and the editors' list are the same query with other filters. Its result is a page of rows and the
number of rows in all:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/posts/PostQuery.scala#run
/** The matching posts, a page of their rows in the language asked for, and how many match in all. */
def run(using session: Session): (Vector[BlogPostSummary], Long) =
  val query = filtered(session.query[BlogPost])
  val posts = sorted(query).offset(offset).limit(limit).list
  val total = query.count
  val translations = Localization.publishedTranslations(posts, locale)
  val rows = posts.map { post =>
    val translated = translations.get(post.id.get)
    BlogPostSummary(
      id = post.id.get.toString,
      version = post.version.get,
      slug = post.slug.get,
      title = translated.map(_.title.get).getOrElse(post.title.get),
      summary = translated.map(_.summary.get).getOrElse(post.summary.get),
      status = post.status.get,
      publishedAt = post.publishedAt.get,
      contentLocale = translated.fold(BlogPost.DefaultLocale)(_.locale.get)
    )
  }
  (rows, total)
```

The filters and the sort order are built from the request's parameters:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/posts/PostQuery.scala#filtered
private def filtered(query: Query[BlogPost]): Query[BlogPost] =
  val byStatus = status.fold(query)(value => query.where(_.status === value))
  if text.isEmpty then byStatus
  else
    val part = text
    if locale == BlogPost.DefaultLocale then
      byStatus.where(p => p.title.iincludesText(part) || p.slug.iincludesText(part) || p.summary.iincludesText(part))
    else
      // In German the published translation's title and summary count as well as the English ones.
      byStatus.where(p =>
        p.title.iincludesText(part) || p.slug.iincludesText(part) || p.summary.iincludesText(part) ||
          existsIn[BlogPostTranslation](t =>
            t.post.col === p.ref && t.published === true &&
              (t.title.iincludesText(part) || t.summary.iincludesText(part))
          )
      )

private def sorted(query: Query[BlogPost]): Query[BlogPost] =
  val primary = sort match
    case "title"      => query.orderBy(p => lower(p.title.col).asc)
    case "title-desc" => query.orderBy(p => lower(p.title.col).desc)
    case "oldest"     => query.orderBy(p => when(p.publishedAt.isEmpty, 1).otherwise(0).asc).orderBy(_.publishedAt.asc)
    case _            => query.orderBy(p => when(p.publishedAt.isEmpty, 1).otherwise(0).asc).orderBy(_.publishedAt.desc)
  primary.orderBy(_.id.asc)
```

* `query[BlogPost].where(...)` takes a typed predicate over the root's members: `===`, `=!=`, `iincludesText` (a
  substring, without regard to case), `&&`, `||`.
* `existsIn[BlogPostTranslation](...)` is a correlated subquery: posts whose published German translation matches as
  well. `t.post.col === p.ref` joins the reference with the outer post.
* `orderBy` takes expressions: `lower(...)`, and `when(...).otherwise(...)` to put posts without a date last.
* `offset`, `limit`, `list` and `count` finish the query. Every value a person typed reaches the database as a
  parameter, never as text in the statement.

Next: [3. The REST contracts](rest.md).

<!-- pages: written by docsSync -->

---

[← 1. The model](model.md) · [Contents](../SUMMARY.md) · [3. The REST contracts →](rest.md)
