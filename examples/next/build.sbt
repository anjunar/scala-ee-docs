// What Scala EE 1.2 brings: the code of the pages that describe it. See README.md.
import org.scalajs.linker.interface.ModuleKind

val scala3 = "3.9.0"
val next   = "1.2.0-SNAPSHOT"
val ui     = "1.2.0"
val ember  = "3.8.0-SNAPSHOT"

ThisBuild / scalaVersion := scala3
ThisBuild / organization := "example"

def ee(name: String) = "com.anjunar" %% name % (if (name.startsWith("scala-ee-ui-")) ui else next)

val munit = "org.scalameta" %% "munit" % "1.2.0" % Test

lazy val root = project.in(file(".")).aggregate(server, client).settings(publish / skip := true)

// #dev
lazy val server = project
  .in(file("server"))
  .enablePlugins(ScalaEeReflectionPlugin, ScalaEeDevPlugin)
  .settings(
    // What the browser loads: built before the server starts, and again after a change of it.
    devPage  := Def.uncached { val _ = (client / Compile / fastLinkJS).value },
    // Files to watch that are not sources of the build.
    devFiles += (ThisBuild / baseDirectory).value.toGlob / "public" / "*.html"
  )
  // #dev
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      ee("scala-ee-orm-core"),
      ee("scala-ee-orm-jdbc"),
      ee("scala-ee-orm-sqlite-jdbc"),
      ee("scala-ee-orm-ddl"),
      ee("scala-ee-servlet"),
      ee("scala-ee-jax-rs-servlet"),
      ee("scala-ee-jax-rs-json-mapper"),
      ee("scala-ee-websocket-live-server"),
      ee("scala-ee-ui-browser-router"),
      ee("scala-ee-ui-browser-controls"),
      ee("scala-ee-ui-browser-forms"),
      ee("scala-ee-ui-rest"),
      "com.anjunar" %% "scala-ee-ui-ember-control" % ember,
      munit
    ),
    Test / fork        := true,
    Test / javaOptions += "--enable-native-access=ALL-UNNAMED"
  )

// #bundle
lazy val client = project
  .in(file("client"))
  .enablePlugins(ScalaJSPlugin, ScalaEeBundlePlugin)
  .settings(
    scalaJSUseMainModuleInitializer := true,
    scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule)),
    bundleAssets += (ThisBuild / baseDirectory).value / "public", // index.html, style sheets, pictures
    bundlePath   := "js",                                         // where index.html looks for the program
    bundleLimit  := Some(100_000)                                 // bytes, compressed with Brotli
  )
  // #bundle
  .settings(libraryDependencies ++= Seq(ee("scala-ee-ui-browser"), ee("scala-ee-ui-rest")))
