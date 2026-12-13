addSbtPlugin("org.scala-js" % "sbt-scalajs" % "1.23.0")
// CDI's plug-in validates the server's deployment and lists its beans for Scala.js; Reflection's describes the
// classes the family looks at.
addSbtPlugin("com.anjunar" % "sbt-scala-ee-cdi" % "1.1.0")
addSbtPlugin("com.anjunar" % "sbt-scala-ee-reflection" % "1.1.0")
// Scala EE UI's rule set ScalaEeUi, which carried the original's scalajs-ui pages over (docs/guide/migrating-from-scalajs-ui.md).
addSbtPlugin("ch.epfl.scala" % "sbt-scalafix" % "0.14.9")
