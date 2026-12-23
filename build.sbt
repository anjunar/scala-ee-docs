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

import com.jsuereth.sbtpgp.PgpKeys.gpgCommand
import org.scalajs.linker.interface.{ESVersion, ModuleKind}

val scala3  = "3.9.0"
val scalaEe = "1.1.0"
val ember   = "3.7.0"

/** The library of the pages has a version of its own: the pages describe the family's `scalaEe`. */
val docsSite = "1.1.4-SNAPSHOT"

ThisBuild / organization := "com.anjunar"
ThisBuild / version      := scalaEe
ThisBuild / scalaVersion := scala3
ThisBuild / scalacOptions ++= Seq("-deprecation", "-feature", "-unchecked")

// Signing with the owner's GnuPG: GPG_COMMAND, else the Windows default installation, else gpg on the PATH.
Global / gpgCommand := {
  val windowsDefault = file("C:/Program Files/GnuPG/bin/gpg.exe")
  sys.env
    .get("GPG_COMMAND")
    .orElse(if (windowsDefault.exists()) Some(windowsDefault.getAbsolutePath) else None)
    .getOrElse("gpg")
}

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
    version         := docsSite,
    // Maven Central, as in the family's members: `site/publishSigned` stages into target/sona-staging, and the owner's
    // release uploads it (scripts/publish-central.ps1).
    description          := "Scala EE Docs: the documentation of the Scala EE family as a Scala EE UI library, with its catalogue, Markdown view, navigation and routes.",
    organizationName     := "Anjunar",
    organizationHomepage := Some(uri("https://github.com/anjunar")),
    homepage             := Some(uri("https://github.com/anjunar/scala-ee-docs")),
    scmInfo              := Some(ScmInfo(uri("https://github.com/anjunar/scala-ee-docs"), "scm:git:https://github.com/anjunar/scala-ee-docs.git")),
    developers           := List(Developer("anjunar", "Patrick Bittner", "", uri("https://github.com/anjunar"))),
    licenses             := List(License.MIT),
    versionScheme        := Some("early-semver"),
    pomIncludeRepository := { _ => false },
    publishMavenStyle    := true,
    publishTo            := {
      if (docsSite.endsWith("-SNAPSHOT")) Some("central-snapshots" at "https://central.sonatype.com/repository/maven-snapshots/")
      else localStaging.value
    },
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
      "com.anjunar"   %% "scala-ee-ui-ember-control"           % ember,
      "com.anjunar"   %% "scala-ee-ui-ember-markdown"          % ember,
      "com.anjunar"   %% "scala-ee-ui-ember-code-highlighting" % ember,
      "org.scalameta" %% "munit"                               % "1.2.0" % Test
    ),
    Compile / sourceGenerators += Def.task {
      val log     = streams.value.log
      val result  = DocsContent.load(contentDirectory.value, examplesDirectory.value)
      val out     = (Compile / sourceManaged).value / "docs" / "GeneratedContent.scala"
      val missing = result.problems.filter(p => p.message.startsWith("no file") || p.message.contains("a snippet needs two"))
      missing.foreach(problem => log.error(problem.toString))
      if (missing.nonEmpty) sys.error("The pages name code that examples/ does not have.")
      IO.write(out, DocsContent.generate(result, scalaEe, "com.anjunar.scalaee.docs.content"))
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
  // A build of code that waits for a release, `examples/<name>/unreleased`, needs snapshots of the members.
  val (waiting, builds) = Option(examplesDirectory.value.listFiles()).toSeq.flatten
    .filter(dir => (dir / "build.sbt").isFile)
    .sortBy(_.getName)
    .partition(dir => (dir / "unreleased").exists && !sys.props.get("docs.unreleased").contains("true"))
  waiting.foreach(dir => log.warn(s"examplesCheck: ${dir.getName} waits for a release; -Ddocs.unreleased=true checks it against local snapshots"))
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

/** The icon font the controls' styles (`app/web/ui`) name, an npm package: from this directory's `node_modules`, or from
  * the checkouts beside it that have it installed.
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
