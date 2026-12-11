// #build
import org.scalajs.linker.interface.ModuleKind

val scala3  = "3.9.0"
val scalaEe = "1.1.0-SNAPSHOT"

ThisBuild / scalaVersion := scala3
ThisBuild / organization := "example"
// While 1.1 is a snapshot: one release of Reflection on every class path.
ThisBuild / dependencyOverrides ++= Seq(ee("scala-ee-reflection-api"), ee("scala-ee-reflection-runtime"))

def ee(name: String) = "com.anjunar" %% name % scalaEe

/** The model and the REST contract: compiled for the JVM (the server) and for Scala.js (the browser). */
lazy val shared = projectMatrix
  .in(file("shared"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(ee("scala-ee-property"), ee("scala-ee-validation"), ee("scala-ee-jax-rs-api"))
  )
  .jvmPlatform(scalaVersions = Seq(scala3))
  .jsPlatform(scalaVersions = Seq(scala3))

/** The server: CDI starts Servlet's engine with the REST application. */
lazy val server = project
  .in(file("server"))
  .dependsOn(shared.jvm(scala3))
  .enablePlugins(ScalaEeCdiPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    cdiApplication  := true,
    libraryDependencies ++= Seq(
      ee("scala-ee-servlet-cdi"),
      ee("scala-ee-jax-rs"),
      ee("scala-ee-jax-rs-cdi"),
      ee("scala-ee-jax-rs-servlet"),
      ee("scala-ee-jax-rs-json-mapper"),
      ee("scala-ee-json-mapper-validation"),
      ee("scala-ee-validation-property"),
      ee("scala-ee-jax-rs-testkit") % Test,
      "org.scalameta" %% "munit" % "1.2.0" % Test
    ),
    Compile / run / fork          := true,
    Compile / run / baseDirectory := (ThisBuild / baseDirectory).value
  )

/** The browser's program: one ES module in `public/`, beside `index.html`. */
lazy val client = project
  .in(file("client"))
  .dependsOn(shared.js(scala3))
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-browser"),
      ee("scala-ee-ui-browser-forms"),
      ee("scala-ee-jax-rs-json-mapper")
    ),
    scalaJSUseMainModuleInitializer := true,
    scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule)),
    Compile / fastLinkJS / scalaJSLinkerOutputDirectory := (ThisBuild / baseDirectory).value / "public" / "js"
  )
// #build
