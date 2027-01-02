// Scala EE Docs: the documentation of the Scala EE family.
//
//   content/    the pages, Markdown, one directory per language; SUMMARY.md names them in their order
//   examples/   the code the pages show: complete sbt builds, compiled and tested (`examplesCheck`)
//   site/       the pages as a Scala EE UI library, for Scala.js and for the JVM: the catalogue, the Markdown view, the
//               navigation, the routes
//   islands/    the browser's programs in that library: the live examples and the pieces of the home page
//   app/        the site on its own, a document around the library: rendered on Node.js and hydrated in the browser, or on
//               a server of the JVM, whose pages live there (Scala EE Remote)
//   tools/      the development server and the static export (Node.js)
//
// `sbt docsCheck` checks the pages against the examples; `sbt docsSync` writes the examples' code into the pages;
// `sbt assets` links the site (target/site); `npm run serve` shows it on http://localhost:8140/.

import com.jsuereth.sbtpgp.PgpKeys.gpgCommand
import org.scalajs.linker.interface.{ESVersion, ModuleKind}

val scala3  = "3.9.0"
val scalaEe = "2.0.0" // the family's version, which the pages describe
val ui      = "2.1.0-SNAPSHOT"
val ember   = "4.0.0"
val remote  = "2.1.0-SNAPSHOT" // for the site on a server of the JVM, and its tests

/** The library of the pages has a version of its own: the pages describe the family's `scalaEe`. */
val docsSite = "2.0.0"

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

def eeUi(name: String): ModuleID = "com.anjunar" %% name % ui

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
  .aggregate((site.projectRefs ++ app.projectRefs ++ Seq("islandsUi", "islandsEmber", "islandsHome").map(LocalProject(_)))*)
  .settings(name := "scala-ee-docs", publish / skip := true)

lazy val esModule = Seq(
  scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.ESModule).withESFeatures(_.withESVersion(ESVersion.ES2021)))
)

/** What the library and the home page's pieces share: the family, code in its colours. */
lazy val sharedSources = Compile / unmanagedSourceDirectories +=
  (LocalRootProject / baseDirectory).value / "site" / "src" / "shared" / "scala"

/** A program of the library's for the browser, which fills elements of a page (Scala EE UI's `IslandElement`): one script,
  * made small, in the library's JARs under the name of `DocsFiles`. None of them needs the library, whose JARs have them.
  */
def island(id: String, directory: String, dependencies: ModuleID*): Project =
  Project(id, file("islands") / directory)
    .enablePlugins(ScalaJSPlugin)
    .settings(
      name                            := s"scala-ee-docs-island-$directory",
      publish / skip                  := true,
      scalaJSUseMainModuleInitializer := true,
      scalaJSLinkerConfig ~= (_.withESFeatures(_.withESVersion(ESVersion.ES2021)).withSourceMap(false)),
      Compile / fullLinkJS / scalaJSLinkerConfig ~= (_.withClosureCompiler(true): @scala.annotation.nowarn),
      libraryDependencies ++= dependencies
    )

/** The components of a guide's example build, whose code the pages show. */
def examplesOf(guide: String) = Seq(
  reflectionScope := ReflectionScope.Annotated, // the models that the examples' forms bind
  Compile / unmanagedSourceDirectories ++= Seq(
    examplesDirectory.value / "guides" / guide / "src" / "main" / "scala" / "guides" / guide / "demo",
    (LocalRootProject / baseDirectory).value / "islands" / "shared" / "src" / "main" / "scala"
  )
)

lazy val islandsUi = island(
  "islandsUi",
  "ui",
  eeUi("scala-ee-ui-browser"),
  eeUi("scala-ee-ui-browser-router"),
  eeUi("scala-ee-ui-browser-controls"),
  eeUi("scala-ee-ui-browser-charts"),
  eeUi("scala-ee-ui-browser-forms"),
  eeUi("scala-ee-ui-browser-viewport"),
  eeUi("scala-ee-ui-browser-webauthn"),
  eeUi("scala-ee-ui-rest")
).enablePlugins(ScalaEeReflectionPlugin).settings(examplesOf("ui"))

lazy val islandsEmber = island(
  "islandsEmber",
  "ember",
  eeUi("scala-ee-ui-browser"),
  eeUi("scala-ee-ui-browser-forms"),
  eeUi("scala-ee-ui-browser-viewport"),
  "com.anjunar" %% "scala-ee-ui-ember-control" % ember
).enablePlugins(ScalaEeReflectionPlugin).settings(examplesOf("ember"))

lazy val islandsHome = island(
  "islandsHome",
  "home",
  eeUi("scala-ee-ui-browser"),
  eeUi("scala-ee-ui-browser-router"),
  eeUi("scala-ee-ui-browser-forms"),
  "com.anjunar" %% "scala-ee-ui-ember-code-highlighting" % ember
).settings(sharedSources)

/** The programs in the library's JARs, and the notices of what is compiled into them. */
lazy val islandPrograms = Compile / resourceGenerators += Def.task {
  val _ = ((islandsUi / Compile / fullLinkJS).value, (islandsEmber / Compile / fullLinkJS).value, (islandsHome / Compile / fullLinkJS).value)
  val linked = Seq(
    (islandsUi / Compile / fullLinkJS / scalaJSLinkerOutputDirectory).value    -> "examples-ui.js",
    (islandsEmber / Compile / fullLinkJS / scalaJSLinkerOutputDirectory).value -> "examples-ember.js",
    (islandsHome / Compile / fullLinkJS / scalaJSLinkerOutputDirectory).value  -> "showpieces.js"
  )
  val managed   = (Compile / resourceManaged).value
  val converter = fileConverter.value
  val libraries = ((islandsUi / Compile / dependencyClasspath).value ++ (islandsEmber / Compile / dependencyClasspath).value ++
    (islandsHome / Compile / dependencyClasspath).value).map(entry => converter.toPath(entry.data).toFile).filter(_.getName.endsWith(".jar")).distinct
  val programs = linked.map { (directory, name) =>
    val program = managed / "scala-ee-docs" / name
    IO.copyFile(directory / "main.js", program)
    program
  }
  val notices = libraries.flatMap { library =>
    scala.util.Using.resource(new java.util.jar.JarFile(library)) { jar =>
      Seq("NOTICE", "LICENSE-Apache-2.0.txt").flatMap(name => Option(jar.getEntry(name))).map { entry =>
        val notice = managed / "META-INF" / "licenses" / library.getName.replaceFirst("_(?:sjs1_)?3-.*", "") / entry.getName
        IO.write(notice, scala.util.Using.resource(jar.getInputStream(entry))(_.readAllBytes))
        notice
      }
    }
  }
  programs ++ notices
}.taskValue

/** The library's pages run where there is no browser as well: nothing of theirs may name it. What only a browser can do
  * is an island's, in `docs.js` or in `islands/`. Nor may they depend on the machine's language, as `toLowerCase` does.
  */
lazy val withoutBrowser = Compile / sourceGenerators += Def.task {
  val base  = (LocalRootProject / baseDirectory).value / "site" / "src"
  val names = """\b(?:org|scala)\.scalajs\b|\.raw\b|\.to(?:Lower|Upper)Case\b""".r
  val found = for {
    file         <- (((base / "main" / "scala") +++ (base / "shared" / "scala")) ** "*.scala").get().sorted
    (line, index) <- IO.readLines(file).zipWithIndex
    if names.findFirstIn(line).isDefined
  } yield s"${IO.relativize(base, file).getOrElse(file.getName)}:${index + 1}: ${line.trim}"
  found.foreach(place => streams.value.log.error(s"A page of the library cannot ask the browser, nor the machine's language: $place"))
  if (found.nonEmpty) sys.error("The library's pages name the browser or the machine's language.")
  Seq.empty[File]
}.taskValue

/** The pages as a library: any Scala EE UI application mounts its routes (the site of `app/`, a site of the stack). One
  * source for two rows, `site` for Scala.js (`scala-ee-docs-site_sjs1_3`) and `siteJVM` for pages that run on a server
  * (Scala EE Remote; `scala-ee-docs-site_3`). Both have the browser's programs as files (`DocsFiles`).
  *
  * A row's `baseDirectory` is sbt's `.sbt/matrix/<id>`: a path into the module is `projectMatrixBaseDirectory`.
  */
lazy val site = projectMatrix
  .in(file("site"))
  .defaultAxes(VirtualAxis.js, VirtualAxis.scalaABIVersion(scala3)) // the Scala.js row keeps the plain ID
  .jsPlatform(scalaVersions = Seq(scala3), settings = esModule)
  .jvmPlatform(scalaVersions = Seq(scala3))
  .settings(sharedSources, withoutBrowser, islandPrograms)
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
    libraryDependencies ++= Seq(
      eeUi("scala-ee-ui-browser"),
      eeUi("scala-ee-ui-browser-router"),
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

/** The library's row for the browser and Node.js. */
lazy val siteJS = site.js(scala3)

/** The site on its own, a document around the library. `app` renders it on Node.js and hydrates it in the browser, in one
  * module: `renderPage` and `boot`. `appJVM` is the same site on a server of the JVM, whose pages live there with Scala
  * EE Remote: `appJVM/run`, and what the tests of the library on the JVM need.
  */
lazy val app = projectMatrix
  .in(file("app"))
  .dependsOn(site)
  .defaultAxes(VirtualAxis.js, VirtualAxis.scalaABIVersion(scala3))
  .jsPlatform(scalaVersions = Seq(scala3), settings = esModule)
  .jvmPlatform(
    Seq(scala3),
    Nil,
    (_: Project)
      .enablePlugins(ScalaEeReflectionPlugin) // the endpoint of the pages
      .settings(
        reflectionScope := ReflectionScope.Annotated,
        run / fork      := true,
        run / forkOptions := Def.uncached((run / forkOptions).value.withWorkingDirectory((LocalRootProject / baseDirectory).value)),
        libraryDependencies ++= Seq(
          "com.anjunar" %% "scala-ee-remote"         % remote,
          "com.anjunar" %% "scala-ee-websocket"      % scalaEe,
          "com.anjunar" %% "scala-ee-remote-testkit" % remote % Test
        )
      )
  )
  .settings(
    name            := "scala-ee-docs-app",
    publish / skip  := true,
    libraryDependencies ++= Seq(eeUi("scala-ee-ui-ssr"), "org.scalameta" %% "munit" % "1.2.0" % Test)
  )

lazy val appJS = app.js(scala3)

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
  resources.foreach(file => IO.copyFile(file, out / "assets" / file.getName))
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
  val _ = (appJS / Compile / fastLinkJS).value
  copySite(
    (LocalRootProject / baseDirectory).value,
    (appJS / Compile / fastLinkJS / scalaJSLinkerOutputDirectory).value,
    (siteJS / Compile / resources).value.filter(_.getParentFile.getName == "scala-ee-docs"),
    streams.value.log
  )
}

assetsRelease / aggregate := false
assetsRelease := Def.uncached {
  val _ = (appJS / Compile / fullLinkJS).value
  copySite(
    (LocalRootProject / baseDirectory).value,
    (appJS / Compile / fullLinkJS / scalaJSLinkerOutputDirectory).value,
    (siteJS / Compile / resources).value.filter(_.getParentFile.getName == "scala-ee-docs"),
    streams.value.log
  )
}
