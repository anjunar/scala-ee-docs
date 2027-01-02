val scalaEe = "2.0.0" // ORM, CDI, WebSocket and what they bring
val ui      = "2.1.0-SNAPSHOT"
val remote  = "2.1.0-SNAPSHOT"

ThisBuild / scalaVersion := "3.9.0"
ThisBuild / organization := "com.example"

// #build
/** The whole application: the model, the pages and the server. The browser gets nothing of it but what the pages show. */
lazy val tasks = project
  .in(file("."))
  .enablePlugins(ScalaEeCdiPlugin, ScalaEeOrmPlugin, ScalaEeDevPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    cdiApplication  := true,
    libraryDependencies ++= Seq(
      "com.anjunar"   %% "scala-ee-remote"              % remote,
      "com.anjunar"   %% "scala-ee-remote-forms"        % remote,  // what is typed in a form outlives a restart
      "com.anjunar"   %% "scala-ee-websocket"           % scalaEe, // the connection of a page
      "com.anjunar"   %% "scala-ee-servlet-cdi"         % "2.0.0", // the server, started by CDI
      "com.anjunar"   %% "scala-ee-ui-browser-router"   % ui,
      "com.anjunar"   %% "scala-ee-ui-browser-forms"    % ui,
      "com.anjunar"   %% "scala-ee-ui-browser-controls" % ui,      // the table
      "com.anjunar"   %% "scala-ee-ui-browser-charts"   % ui,      // the chart
      "com.anjunar"   %% "scala-ee-orm-sqlite-jdbc"     % scalaEe,
      "com.anjunar"   %% "scala-ee-orm-ddl"             % scalaEe,
      "com.anjunar"   %% "scala-ee-orm-json-mapper"     % scalaEe, // forms over entities
      "com.anjunar"   %% "scala-ee-validation-property" % scalaEe,
      "com.anjunar"   %% "scala-ee-remote-testkit"      % remote  % Test,
      "org.scalameta" %% "munit"                        % "1.2.0" % Test
    ),
    // SQLite is a native library, which Java asks to be allowed.
    run / fork         := true,
    run / javaOptions  += "--enable-native-access=ALL-UNNAMED",
    Test / fork        := true,
    Test / javaOptions += "--enable-native-access=ALL-UNNAMED",
    // `sbt dev` reloads the browser for these too.
    devFiles += (ThisBuild / baseDirectory).value.toGlob / "public" / "files" / "*.css"
  )
// #build
