package com.anjunar.scalaee.docs.content

/** A member of the Scala EE family, as the module map shows it.
  *
  * @param id        its name in paths and artifacts: `scala-ee-<id>`, the guide `/guides/<id>`
  * @param standsFor what a Jakarta EE developer knows it as
  * @param row       its place in the map, 0 at the top
  * @param buildsOn  the members its core needs
  * @param worksWith the members it has a module for: needed only by who uses both
  * @param platforms the runtimes where this member runs
  */
final case class FamilyMember(
    id: String,
    name: String,
    standsFor: String,
    row: Int,
    buildsOn: Seq[String],
    worksWith: Seq[String] = Nil,
    platforms: Seq[String] = Nil
) {
  def guide: String = s"/guides/$id"
}

/** The family and its dependencies, read from the published artifacts' descriptors (1.1, Transaction's 1.2): a member builds on what its
  * core artifact depends on, and works with what one of its integration modules depends on.
  */
object Family {

  val rows: Vector[String] = Vector("User interface", "Services", "Data & transport", "Foundation")

  val members: Vector[FamilyMember] = Vector(
    FamilyMember(
      "ui",
      "UI",
      "Browser, SSR, JavaFX",
      0,
      Seq("property"),
      Seq("validation", "cdi", "jax-rs", "json-mapper"),
      Seq("Browser", "Node.js SSR", "JavaFX")
    ),
    FamilyMember(
      "jax-rs",
      "JAX-RS",
      "Jakarta REST",
      1,
      Seq("reflection"),
      Seq("servlet", "cdi", "json-mapper", "validation"),
      Seq("JVM", "Native", "Node.js", "Browser client")
    ),
    FamilyMember(
      "websocket",
      "WebSocket",
      "Jakarta WebSocket",
      1,
      Seq("servlet", "reflection"),
      Seq("cdi"),
      Seq("JVM", "Native", "Node.js")
    ),
    FamilyMember(
      "security",
      "Security",
      "Jakarta Security",
      1,
      Seq("servlet", "jax-rs"),
      Seq("cdi"),
      Seq("JVM", "Native", "Node.js")
    ),
    FamilyMember(
      "mail",
      "Mail",
      "Jakarta Mail",
      1,
      Nil,
      Nil,
      Seq("JVM", "Node.js", "Scala Native")
    ),
    FamilyMember(
      "transaction",
      "Transaction",
      "Jakarta Transactions",
      1,
      Nil,
      Seq("orm", "mail"),
      Seq("JVM", "Node.js")
    ),
    FamilyMember(
      "orm",
      "ORM",
      "Persistence & DDL",
      2,
      Seq("property", "reflection"),
      Seq("cdi", "jax-rs", "json-mapper", "validation", "servlet"),
      Seq("JVM", "Native", "Node.js", "Browser SQLite")
    ),
    FamilyMember(
      "json-mapper",
      "JSON Mapper",
      "JSON Binding",
      2,
      Seq("property", "reflection"),
      Seq("validation", "cdi"),
      Seq("JVM", "Native", "Node.js", "Browser")
    ),
    FamilyMember(
      "validation",
      "Validation",
      "Jakarta Validation",
      2,
      Seq("reflection", "property"),
      Seq("cdi"),
      Seq("JVM", "Native", "Node.js", "Browser")
    ),
    FamilyMember(
      "servlet",
      "Servlet",
      "Servlet 6.1 & HTTP",
      2,
      Seq("reflection"),
      Seq("cdi", "json-mapper"),
      Seq("JVM", "Native", "Node.js")
    ),
    FamilyMember(
      "cdi",
      "CDI",
      "CDI 4.1",
      3,
      Seq("reflection"),
      Nil,
      Seq("JVM", "Native", "Node.js", "Browser")
    ),
    FamilyMember(
      "property",
      "Property",
      "Observable state",
      3,
      Nil,
      Seq("reflection"),
      Seq("JVM", "Native", "Node.js", "Browser")
    ),
    FamilyMember(
      "reflection",
      "Reflection",
      "Build-time TASTy",
      3,
      Nil,
      Nil,
      Seq("JVM", "Native", "Node.js", "Browser")
    )
  )

  private val byId: Map[String, FamilyMember] = members.map(member => member.id -> member).toMap

  def member(id: String): FamilyMember = byId(id)
}
