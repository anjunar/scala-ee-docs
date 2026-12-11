// Scala EE Blog: the blog tutorial (anjunar-blog-tutorial) on the Scala EE family, pure Scala, running on Node.js.
//
//   model/     the entities, the wire classes and the REST contracts (traits); shared by server and browser
//   backend/   the server: Servlet's Node.js engine, CDI, JAX-RS, the ORM over node-postgres, the JSON mapper, Security,
//              Mail. Linked to WebAssembly with JSPI, because the ORM's session waits for PostgreSQL in direct style.
//   frontend/  the pages in Scala EE UI's DSL; linked as an ES module the server imports to render pages (SSR)
//   client/    the browser's entry: hydrates what the server rendered
//
// Build the browser assets and the server with `sbt assets` (target/web, target/server); start with `npm start`.

import org.scalajs.linker.interface.{ESVersion, ModuleKind, OutputPatterns}

lazy val scalaV   = "3.9.0"
lazy val scalaEeV = "1.1.0-SNAPSHOT"
lazy val emberV   = "2.0.0-SNAPSHOT"

ThisBuild / organization := "com.anjunar"
ThisBuild / version      := "0.1.0-SNAPSHOT"
ThisBuild / scalaVersion := scalaV
ThisBuild / scalacOptions ++= Seq("-deprecation", "-feature", "-unchecked")
// Reflection's api and runtime have to be of one release on every class path; the plug-ins bring 1.1.
ThisBuild / dependencyOverrides ++= Seq(
  "com.anjunar" %% "scala-ee-reflection-api"     % scalaEeV,
  "com.anjunar" %% "scala-ee-reflection-runtime" % scalaEeV
)

def ee(name: String): ModuleID = "com.anjunar" %% name % scalaEeV

ThisBuild / scalafixDependencies += "com.anjunar" %% "scala-ee-ui-rules" % scalaEeV

lazy val scalaJavaTime = "io.github.cquiroz" %% "scala-java-time" % "2.6.0"
lazy val secureRandom  = ("org.scala-js" %% "scalajs-java-securerandom" % "1.0.0").cross(CrossVersion.for3Use2_13)
lazy val munit         = "org.scalameta" %% "munit" % "1.2.0" % Test

lazy val root = project
  .in(file("."))
  .aggregate((model.projectRefs ++ backend.projectRefs ++ Seq[ProjectReference](frontend, client))*)
  .settings(name := "scala-ee-blog-projekt", publish / skip := true)

/** Entities, wire classes and contracts, for the server on every platform and for the browser. On the JVM the Ember
  * Markdown parser (pure Scala, published for Scala.js only) is compiled from its 2.0 sources jars in the local Ivy
  * repository, so that both sides check posts with the same parser.
  */
// #model
lazy val model = projectMatrix
  .in(file("model"))
  .withId("model")
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    name            := "scala-ee-blog-model",
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      "com.anjunar" %% "scala-ee-orm-api"     % scalaEeV,
      "com.anjunar" %% "scala-ee-json-mapper" % scalaEeV,
      "com.anjunar" %% "scala-ee-validation"  % scalaEeV,
      "com.anjunar" %% "scala-ee-jax-rs-api"  % scalaEeV,
      munit
    )
  )
// #model
  .jvmPlatform(
    scalaVersions = Seq(scalaV),
    settings = Seq(Compile / sourceGenerators += Def.task {
      val ivy = Path.userHome / ".ivy2" / "local" / "com.anjunar"
      val out = (Compile / sourceManaged).value / "ember"
      IO.delete(out)
      Seq("core", "markdown").flatMap { module =>
        val jar = ivy / s"scalajs-ember-${module}_sjs1_3" / emberV / "srcs" / s"scalajs-ember-${module}_sjs1_3-sources.jar"
        require(jar.isFile, s"$jar is missing: publishLocal scalajs-ember $emberV first")
        IO.unzip(jar, out / module, new SimpleFilter(_.endsWith(".scala"))).toSeq
      }
    }.taskValue)
  )
  .jsPlatform(
    scalaVersions = Seq(scalaV),
    settings = Seq(libraryDependencies ++= Seq("com.anjunar" %% "scalajs-ember-markdown" % emberV, scalaJavaTime))
  )

// #wasm
/** WebAssembly with JSPI, an ES module (`main.mjs`), as Scala EE Servlet and the ORM link their Node.js programs. */
lazy val wasmLinking = Seq(
  scalaJSUseMainModuleInitializer := true,
  scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule)
    .withESFeatures(_.withESVersion(ESVersion.ES2022).withUseWebAssembly(true))
    .withOutputPatterns(OutputPatterns.fromJSFile("%s.mjs"))
    .withWasmFeatures(_.withUseJSPI(true)))
)
// #wasm

/** The server. Common code in `src/main/scala`; what differs per platform in `scalajs` (Node.js: node-postgres,
  * node:crypto, node:net, the pages' module) and `scalajvm` (the JVM and its native image: pgJDBC, the JDK).
  */
// #backend
lazy val backend = projectMatrix
  .in(file("backend"))
  .withId("backend")
  .dependsOn(model)
  .enablePlugins(ScalaEeCdiPlugin)
  .settings(
    name            := "scala-ee-blog-backend",
    reflectionScope := ReflectionScope.Annotated,
    cdiApplication  := true,
    libraryDependencies ++= Seq(
      "scala-ee-servlet", "scala-ee-servlet-cdi", "scala-ee-jax-rs", "scala-ee-jax-rs-cdi", "scala-ee-jax-rs-servlet",
      "scala-ee-jax-rs-json-mapper", "scala-ee-json-mapper-cdi", "scala-ee-json-mapper-time",
      "scala-ee-json-mapper-validation-cdi", "scala-ee-validation-cdi", "scala-ee-orm-core", "scala-ee-orm-cdi",
      "scala-ee-orm-rs", "scala-ee-orm-rs-json", "scala-ee-orm-json-mapper", "scala-ee-orm-validation",
      "scala-ee-orm-ddl", "scala-ee-security", "scala-ee-security-cdi", "scala-ee-mail", "scala-ee-mail-smtp"
    ).map(name => "com.anjunar" %% name % scalaEeV) :+ munit,
    Compile / mainClass := Some("com.anjunar.blog.server.ServerMain")
  )
  .jvmPlatform(
    scalaVersions = Seq(scalaV),
    settings = Seq(
      libraryDependencies ++= Seq(
        "com.anjunar"    %% "scala-ee-orm-jdbc" % scalaEeV,
        "org.postgresql"  % "postgresql"        % "42.7.13"
      ),
      run / fork := true
    )
  )
  .jsPlatform(
    scalaVersions = Seq(scalaV),
    settings = Seq(libraryDependencies ++= Seq("com.anjunar" %% "scala-ee-orm-node" % scalaEeV, secureRandom)) ++
      wasmLinking
  )
// #backend

/** The pages: one module for the browser's bundle and the server's rendering. */
lazy val frontend = project
  .in(file("frontend"))
  .dependsOn(model.js(scalaV))
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(
    name            := "scala-ee-blog-frontend",
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-browser"),
      ee("scala-ee-ui-browser-router"),
      ee("scala-ee-ui-browser-forms"),
      ee("scala-ee-ui-browser-controls"),
      ee("scala-ee-ui-ssr"),
      ee("scala-ee-ui-rest"),
      ee("scala-ee-jax-rs-client"),
      ee("scala-ee-jax-rs-json-mapper"),
      ee("scala-ee-orm-json-mapper"),
      ee("scala-ee-json-mapper-time"),
      "com.anjunar" %% "scalajs-ember-control" % emberV,
      secureRandom,
      munit
    ),
    scalaJSUseMainModuleInitializer := false,
    scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule)
      .withESFeatures(_.withESVersion(ESVersion.ES2021))
      .withOutputPatterns(OutputPatterns.fromJSFile("%s.mjs")))
  )

lazy val client = project
  .in(file("client"))
  .dependsOn(frontend)
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(
    name                            := "scala-ee-blog-client",
    reflectionScope                 := ReflectionScope.Annotated,
    scalaJSUseMainModuleInitializer := true,
    scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule)
      .withESFeatures(_.withESVersion(ESVersion.ES2021)))
  )

/** The server program and the browser's assets under target/app/: server/ (main.mjs + wasm), web/ (the client's
  * bundle, styles, fonts), ssr/ (the pages for the server's rendering). `assets` links for development (fastLinkJS),
  * `assetsRelease` with the optimizer (fullLinkJS), as for a measurement or a release.
  */
lazy val assets        = taskKey[File]("Links server, pages and client (fastLinkJS) and copies them under target/app.")
lazy val assetsRelease = taskKey[File]("Links server, pages and client (fullLinkJS) and copies them under target/app.")
assets / aggregate        := false
assetsRelease / aggregate := false
assets := Def.uncached {
  val _ = (backend.js(scalaV) / Compile / fastLinkJS).value
  val _ = (frontend / Compile / fastLinkJS).value
  val _ = (client / Compile / fastLinkJS).value
  copyAssets(
    (LocalRootProject / baseDirectory).value,
    (backend.js(scalaV) / Compile / fastLinkJS / scalaJSLinkerOutputDirectory).value,
    (frontend / Compile / fastLinkJS / scalaJSLinkerOutputDirectory).value,
    (client / Compile / fastLinkJS / scalaJSLinkerOutputDirectory).value,
    (frontend / Compile / resourceDirectory).value
  )
}
assetsRelease := Def.uncached {
  val _ = (backend.js(scalaV) / Compile / fullLinkJS).value
  val _ = (frontend / Compile / fullLinkJS).value
  val _ = (client / Compile / fullLinkJS).value
  copyAssets(
    (LocalRootProject / baseDirectory).value,
    (backend.js(scalaV) / Compile / fullLinkJS / scalaJSLinkerOutputDirectory).value,
    (frontend / Compile / fullLinkJS / scalaJSLinkerOutputDirectory).value,
    (client / Compile / fullLinkJS / scalaJSLinkerOutputDirectory).value,
    (frontend / Compile / resourceDirectory).value
  )
}

def copyAssets(base: File, server: File, ssr: File, web: File, resources: File): File = {
  val out = base / "target" / "app"
  IO.delete(out)
  IO.copyDirectory(server, out / "server")
  IO.copyDirectory(ssr, out / "ssr")
  IO.copyDirectory(web, out / "web")
  IO.copyDirectory(resources / "web", out / "web")
  // The editor's icon font: a font file from npm (@fontsource/material-icons), no code.
  val iconFont = base / "node_modules" / "@fontsource" / "material-icons" / "files" / "material-icons-latin-400-normal.woff2"
  require(iconFont.isFile, "Run npm ci before building the assets.")
  IO.copyFile(iconFont, out / "web" / "material-icons.woff2")
  IO.copyFile(iconFont.getParentFile.getParentFile / "LICENSE", out / "web" / "material-icons-LICENSE.txt")
  out
}

/** The JVM server's class path (`target/app-jvm/classpath.txt`), for `java -cp` and for GraalVM's native-image. */
lazy val jvmClasspath = taskKey[File]("Writes the JVM server's runtime class path to target/app-jvm/classpath.txt.")
jvmClasspath / aggregate := false
jvmClasspath := Def.uncached {
  val converter = fileConverter.value
  val entries   = (backend.jvm(scalaV) / Runtime / fullClasspath).value.map(a => converter.toPath(a.data).toAbsolutePath.toString)
  val out       = (LocalRootProject / baseDirectory).value / "target" / "app-jvm" / "classpath.txt"
  IO.write(out, entries.mkString(java.io.File.pathSeparator))
  out
}
