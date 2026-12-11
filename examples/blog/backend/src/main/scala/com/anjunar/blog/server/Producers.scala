package com.anjunar.blog.server

import com.anjunar.scalaee.cdi.inject.{Disposes, Produces, Singleton}
import com.anjunar.scalaee.orm.{Database, Root, SessionScope, SessionScopes}
import com.anjunar.scalaee.orm.ddl.{DdlManager, MigrationOptions, MigrationStatus}
import com.anjunar.scalaee.reflection.{ClassDescriptor, ClassKind, Reflection}
import com.anjunar.scalaee.servlet.cdi.ServerStartup
import com.anjunar.blog.server.platform.DatabaseSource

/** The server's beans: settings, the database (node-postgres, its schema migrated by the ORM's DDL manager at the
  * first use), the session scope (no tenants, English as the ORM's locale), and Servlet's automatic start in direct
  * style: a request's code waits for PostgreSQL as if it blocked, and Node.js serves other requests meanwhile.
  */
@Singleton
class Producers:

  @Produces
  @Singleton
  def config(): ServerConfig = ServerConfig.load()

  @Produces
  @Singleton
  // #database
  def database(config: ServerConfig): Database =
    val database = new Database(DatabaseSource.open(config.databaseUrl, config.databasePool))
    try
      Schema.migrate(database)
      database
    catch
      case error: Throwable =>
        database.source.close()
        throw error
  // #database

  def closeDatabase(@Disposes database: Database): Unit = database.source.close()

  @Produces
  @Singleton
  def sessionScopes(): SessionScopes = SessionScopes.fixed(SessionScope())

  @Produces
  def startup(config: ServerConfig): ServerStartup = ServerStartup(host = config.host, port = config.port)

/** The tables of every root the model describes, created or changed by the ORM's DDL manager. A change that would
  * lose data waits for an approval in `BLOG_SCHEMA_APPROVALS` (comma separated).
  */
// #schema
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
// #schema
