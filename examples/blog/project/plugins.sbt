addSbtPlugin("org.scala-js" % "sbt-scalajs" % "1.23.0")
// The Scala EE family's 1.1 line from the local Ivy repository until it is on Maven Central. CDI's plug-in validates
// the server's deployment and lists its beans for Scala.js; Reflection's describes the classes the family looks at.
addSbtPlugin("com.anjunar" % "sbt-scala-ee-cdi" % "1.1.0-SNAPSHOT")
addSbtPlugin("com.anjunar" % "sbt-scala-ee-reflection" % "1.1.0-SNAPSHOT")
// Scala EE UI's rule set ScalaEeUi, which carried the original's scalajs-ui pages over (docs/guide/migrating-from-scalajs-ui.md).
addSbtPlugin("ch.epfl.scala" % "sbt-scalafix" % "0.14.9")
