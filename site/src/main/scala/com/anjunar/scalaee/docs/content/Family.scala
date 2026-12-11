package com.anjunar.scalaee.docs.content

/** A member of the Scala EE family, as the module map shows it.
  *
  * @param id        its name in paths and artifacts: `scala-ee-<id>`, the guide `/guides/<id>`
  * @param standsFor what a Jakarta EE developer knows it as
  * @param row       its place in the map, 0 at the top
  * @param buildsOn  the members its core needs
  * @param worksWith the members it has a module for: needed only by who uses both
  */
final case class FamilyMember(
    id: String,
    name: String,
    standsFor: String,
    row: Int,
    buildsOn: Seq[String],
    worksWith: Seq[String] = Nil
) {
  def guide: String = s"/guides/$id"
}

/** The family and its dependencies, read from the published artifacts' descriptors (1.1): a member builds on what its
  * core artifact depends on, and works with what one of its integration modules depends on.
  */
object Family {

  val rows: Vector[String] = Vector("User interface", "Services", "Data and transport", "Foundation")

  val members: Vector[FamilyMember] = Vector(
    FamilyMember("ui", "UI", "Browser, server rendering, JavaFX", 0, Seq("property"), Seq("validation", "cdi", "jax-rs", "json-mapper")),
    FamilyMember("jax-rs", "JAX-RS", "Jakarta REST", 1, Seq("reflection"), Seq("servlet", "cdi", "json-mapper", "validation")),
    FamilyMember("websocket", "WebSocket", "Jakarta WebSocket", 1, Seq("servlet", "reflection"), Seq("cdi")),
    FamilyMember("security", "Security", "Jakarta Security", 1, Seq("servlet", "jax-rs"), Seq("cdi")),
    FamilyMember("mail", "Mail", "Jakarta Mail", 1, Nil),
    FamilyMember("orm", "ORM", "Persistence", 2, Seq("property", "reflection"), Seq("cdi", "jax-rs", "json-mapper", "validation", "servlet")),
    FamilyMember("json-mapper", "JSON Mapper", "JSON Binding", 2, Seq("property", "reflection"), Seq("validation", "cdi")),
    FamilyMember("validation", "Validation", "Jakarta Validation", 2, Seq("reflection", "property"), Seq("cdi")),
    FamilyMember("servlet", "Servlet", "Servlet 6.1, HTTP server", 2, Seq("reflection"), Seq("cdi", "json-mapper")),
    FamilyMember("cdi", "CDI", "CDI 4.1", 3, Seq("reflection")),
    FamilyMember("property", "Property", "Observable state", 3, Nil, Seq("reflection")),
    FamilyMember("reflection", "Reflection", "Build-time reflection", 3, Nil)
  )

  private val byId: Map[String, FamilyMember] = members.map(member => member.id -> member).toMap

  def member(id: String): FamilyMember = byId(id)
}
