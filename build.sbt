// Scala EE Docs: the documentation of the Scala EE family.
//
//   content/    the pages, Markdown, one directory per language; SUMMARY.md names them in their order
//   examples/   the code the pages show: complete sbt builds, compiled and tested (`examplesCheck`)
//   site/       the pages as a Scala EE UI library: the catalogue, the Markdown view, the navigation, the routes
//   app/        the site on its own: a document around the library, rendered on Node.js and hydrated in the browser
//   tools/      the development server and the static export (Node.js)
//
// `sbt docsCheck` checks the pages against the examples; `sbt docsSync` writes the examples' code into the pages;
// `sbt assets` links the site (target/site); `npm run serve` shows it on http://localhost:8140/.

import org.scalajs.linker.interface.{ESVersion, ModuleKind}

val scala3  = "3.9.0"
val scalaEe = "1.1.0-SNAPSHOT"
val ember   = "2.0.0-SNAPSHOT"

ThisBuild / organization := "com.anjunar"
ThisBuild / version      := scalaEe
ThisBuild / scalaVersion := scala3
ThisBuild / scalacOptions ++= Seq("-deprecation", "-feature", "-unchecked")
// While 1.1 is a snapshot: one release of Reflection on every class path.
ThisBuild / dependencyOverrides ++= Seq(
  "com.anjunar" %% "scala-ee-reflection-api"     % scalaEe,
  "com.anjunar" %% "scala-ee-reflection-runtime" % scalaEe
)

def ee(name: String): ModuleID = "com.anjunar" %% name % scalaEe

lazy val contentDirectory  = settingKey[File]("The pages: content/<locale>/*.md with SUMMARY.md.")
lazy val examplesDirectory = settingKey[File]("The builds whose code the pages show.")
lazy val docsCheck         = taskKey[Unit]("Checks the pages: snippets as the examples have them, links, SUMMARY.md.")
lazy val docsSync          = taskKey[Seq[File]]("Writes the examples' code into the pages' snippet blocks.")
lazy val examplesCheck     = taskKey[Unit]("Compiles and tests every build under examples/ (a forked sbt each).")
lazy val assets            = taskKey[File]("Links the site for development and copies it with its styles to target/site.")
lazy val assetsRelease     = taskKey[File]("Links the site with the optimizer and copies it with its styles to target/site.")

ThisBuild / contentDirectory  := (LocalRootProject / baseDirectory).value / "content"
ThisBuild / examplesDirectory := (LocalRootProject / baseDirectory).value / "examples"

lazy val root = project
  .in(file("."))
  .aggregate(site, app)
  .settings(name := "scala-ee-docs", publish / skip := true)

lazy val esModule = Seq(
  scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule).withESFeatures(_.withESVersion(ESVersion.ES2021)))
)

/** The pages as a library: any Scala EE UI application mounts its routes (the site of `app/`, a tenant of the stack).
  * The live examples on the pages are the components of `examples/guides/{ui,ember}/…/demo`, compiled here as well; the
  * application that links them enables Reflection's plug-in and links the controls' styles.
  */
lazy val site = project
  .in(file("site"))
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(esModule)
  .settings(
    name            := "scala-ee-docs-site",
    reflectionScope := ReflectionScope.Annotated,
    Compile / unmanagedSourceDirectories ++= Seq("ui", "ember").map { guide =>
      examplesDirectory.value / "guides" / guide / "src" / "main" / "scala" / "guides" / guide / "demo"
    },
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-browser"),
      ee("scala-ee-ui-browser-router"),
      ee("scala-ee-ui-browser-controls"),
      ee("scala-ee-ui-browser-forms"),
      ee("scala-ee-ui-browser-viewport"),
      ee("scala-ee-ui-browser-webauthn"),
      ee("scala-ee-ui-rest"),
      "com.anjunar"   %% "scalajs-ember-control"           % ember,
      "com.anjunar"   %% "scalajs-ember-markdown"          % ember,
      "com.anjunar"   %% "scalajs-ember-code-highlighting" % ember,
      "org.scalameta" %% "munit"                           % "1.2.0" % Test
    ),
    Compile / sourceGenerators += Def.task {
      val log     = streams.value.log
      val result  = DocsContent.load(contentDirectory.value, examplesDirectory.value)
      val out     = (Compile / sourceManaged).value / "docs" / "GeneratedContent.scala"
      val missing = result.problems.filter(p => p.message.startsWith("no file") || p.message.contains("a snippet needs two"))
      missing.foreach(problem => log.error(problem.toString))
      if (missing.nonEmpty) sys.error("The pages name code that examples/ does not have.")
      IO.write(out, DocsContent.generate(result, version.value, "com.anjunar.scalaee.docs.content"))
      Seq(out)
    }.taskValue
  )

/** The site on its own: `renderPage` for Node.js and `boot` for the browser, in one module. */
lazy val app = project
  .in(file("app"))
  .dependsOn(site)
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(esModule)
  .settings(
    name                            := "scala-ee-docs-app",
    reflectionScope                 := ReflectionScope.Annotated,
    publish / skip                  := true,
    scalaJSUseMainModuleInitializer := false,
    libraryDependencies ++= Seq(ee("scala-ee-ui-ssr"))
  )

docsCheck / aggregate := false
docsCheck := Def.uncached {
  val log    = streams.value.log
  val result = DocsContent.load(contentDirectory.value, examplesDirectory.value)
  result.stale.foreach { case (file, _) => log.error(s"$file: a snippet, or the links below the page, are not as docsSync writes them") }
  result.problems.foreach(problem => log.error(problem.toString))
  if (result.problems.nonEmpty || result.stale.nonEmpty) sys.error("The pages have problems.")
  log.info(s"docsCheck: ${result.locales.map(l => s"${l.code} ${l.pages.size} pages").mkString(", ")}, no problems")
}

docsSync / aggregate := false
docsSync := Def.uncached {
  val written = DocsContent.sync(contentDirectory.value, examplesDirectory.value)
  written.foreach(file => streams.value.log.info(s"docsSync: wrote $file"))
  written
}

examplesCheck / aggregate := false
examplesCheck := Def.uncached {
  val log    = streams.value.log
  val builds = Option(examplesDirectory.value.listFiles()).toSeq.flatten.filter(dir => (dir / "build.sbt").isFile).sortBy(_.getName)
  builds.foreach { dir =>
    val commands = IO.readLines(dir / "check.sbt-commands").map(_.trim).filter(line => line.nonEmpty && !line.startsWith("#"))
    log.info(s"examplesCheck: ${dir.getName}: sbt ${commands.mkString("; ")}")
    val windows = sys.props("os.name").toLowerCase.contains("windows")
    val command = (if (windows) Seq("cmd", "/c", "sbt") else Seq("sbt")) ++ Seq("--server", commands.mkString("; "))
    val output  = new StringBuilder
    val exit    = scala.sys.process.Process(command, dir).!(scala.sys.process.ProcessLogger(line => { output.append(line).append('\n'); () }))
    val text    = output.toString
    // sbt on Windows has answered 0 for a failed task: the log decides too.
    val succeeded = text.linesIterator.count(_.startsWith("[success]"))
    if (exit != 0 || text.linesIterator.exists(_.startsWith("[error]")) || succeeded < commands.size) {
      text.linesIterator.filter(_.startsWith("[error]")).take(40).foreach(line => log.error(line))
      sys.error(s"examples/${dir.getName} failed: exit $exit, $succeeded of ${commands.size} commands succeeded")
    }
    text.linesIterator.filter(line => line.contains("passed:") || line.startsWith("[success]")).foreach(line => log.info(s"  $line"))
  }
  log.info(s"examplesCheck: ${builds.size} build(s) passed")
}

/** The controls' styles and the icon font they name, npm packages: from this directory's `node_modules`, or from the
  * checkouts beside it that have them installed.
  */
def npmPackage(base: File, name: String): File = {
  val places = Seq(base, base / ".." / "scala-ee-ui", base / ".." / "_stack" / "anjunar-distribution")
  places.map(_ / "node_modules" / name).find(_.isDirectory).getOrElse {
    sys.error(s"The npm package $name is missing: npm install, in $base")
  }
}

def copySite(base: File, linked: File, resources: Seq[File], log: Logger): File = {
  val out = base / "target" / "site"
  IO.delete(out)
  IO.copyDirectory(linked, out / "assets")
  resources.filter(_.isDirectory).foreach(dir => IO.copyDirectory(dir, out / "assets"))
  IO.copyDirectory(base / "app" / "web", out)
  val styles = npmPackage(base, "@anjunar/scalajs-ui").getCanonicalFile
  (styles ** "*.css").get().foreach(file => IO.copyFile(file, out / "ui" / IO.relativize(styles, file).get))
  IO.copyFile(
    npmPackage(base, "@fontsource/material-icons") / "files" / "material-icons-latin-400-normal.woff2",
    out / "fonts" / "material-icons.woff2"
  )
  log.info(s"site: $out")
  out
}

assets / aggregate := false
assets := Def.uncached {
  val _ = (app / Compile / fastLinkJS).value
  copySite(
    (LocalRootProject / baseDirectory).value,
    (app / Compile / fastLinkJS / scalaJSLinkerOutputDirectory).value,
    Seq((site / Compile / resourceDirectory).value / "scala-ee-docs"),
    streams.value.log
  )
}

assetsRelease / aggregate := false
assetsRelease := Def.uncached {
  val _ = (app / Compile / fullLinkJS).value
  copySite(
    (LocalRootProject / baseDirectory).value,
    (app / Compile / fullLinkJS / scalaJSLinkerOutputDirectory).value,
    Seq((site / Compile / resourceDirectory).value / "scala-ee-docs"),
    streams.value.log
  )
}
