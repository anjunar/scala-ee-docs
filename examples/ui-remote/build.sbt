val scalaEe = "1.2.0-SNAPSHOT"

ThisBuild / scalaVersion := "3.9.0"
ThisBuild / organization := "com.example"

def ee(name: String) = "com.anjunar" %% name % scalaEe

// #build
/** The whole application: the model, the pages and the server. The browser gets nothing of it but what the pages show. */
lazy val tasks = project
  .in(file("."))
  .enablePlugins(ScalaEeCdiPlugin, ScalaEeOrmPlugin, ScalaEeDevPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    cdiApplication  := true,
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-browser-forms"),
      ee("scala-ee-ui-browser-router"),
      ee("scala-ee-ui-remote"),
      ee("scala-ee-servlet-cdi"),
      ee("scala-ee-websocket"),
      ee("scala-ee-validation-property"),
      ee("scala-ee-orm-sqlite-jdbc"),
      ee("scala-ee-orm-ddl"),
      ee("scala-ee-orm-cdi")
    ),
    Compile / run / fork        := true,
    // SQLite is a native library, which Java asks to be allowed.
    Compile / run / javaOptions += "--enable-native-access=ALL-UNNAMED",
    devFiles += (ThisBuild / baseDirectory).value.toGlob / "public" / "*.css"
  )
// #build
