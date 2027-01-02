// The examples of the guides: one module per member of the family, each compiled and tested.
// A guide shows the code between the marker lines of these files.

val scala3  = "3.9.0"
val scalaEe = "2.0.0"

ThisBuild / scalaVersion := scala3
ThisBuild / organization := "example"

def ee(name: String) = "com.anjunar" %% name % (if (name.startsWith("scala-ee-ui-")) "2.1.0-SNAPSHOT" else scalaEe)

val munit = "org.scalameta" %% "munit" % "1.2.0" % Test

lazy val root = project
  .in(file("."))
  .aggregate(reflection, property, cdi, validation, jsonMapper, servlet, jaxRs, orm, ui, uiServices, uiJavafx, ember, security, websocket, mail, transaction)
  .settings(publish / skip := true)

// #reflection
lazy val reflection = project
  .in(file("reflection"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(libraryDependencies += munit)
// #reflection

// #property
lazy val property = project
  .in(file("property"))
  .enablePlugins(ScalaEeReflectionPlugin) // the resolution engine, paths and the policy read the model through it
  .settings(
    libraryDependencies ++= Seq(
      ee("scala-ee-property"),            // the core: properties, collections, derived values
      ee("scala-ee-property-resolution"), // logical properties of a described class
      ee("scala-ee-property-path"),       // typed paths through a model
      ee("scala-ee-property-policy"),     // who may read and write which property
      munit
    )
  )
// #property

// #cdi
lazy val cdi = project
  .in(file("cdi"))
  .enablePlugins(ScalaEeCdiPlugin) // brings Reflection's plug-in, the container and its validation
  .settings(
    cdiApplication                := true, // this module assembles the deployment: validate it before run and test
    reflectionScope               := ReflectionScope.Annotated,
    ReflectTest / reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(ee("scala-ee-cdi-testkit") % Test, munit)
  )
// #cdi

// #validation
lazy val validation = project
  .in(file("validation"))
  .enablePlugins(ScalaEeValidationPlugin) // the catalogs and the build check; brings Reflection's plug-in
  .settings(
    validationMessagesPackage := "guides.validation",
    libraryDependencies ++= Seq(
      ee("scala-ee-validation-property"), // constraints on Property's holders, live validation
      munit
    )
  )
// #validation

// #json-mapper
lazy val jsonMapper = project
  .in(file("json-mapper"))
  .enablePlugins(ScalaEeReflectionPlugin) // describes the model classes the mapper binds
  .settings(
    libraryDependencies ++= Seq(
      ee("scala-ee-json-mapper"),            // the mapper, and scala-ee-json: the JSON tree, reader and writer
      ee("scala-ee-json-mapper-time"),       // codecs for java.time
      ee("scala-ee-json-mapper-validation"), // validates what a document writes into or creates
      ee("scala-ee-json-mapper-policy"),     // the Property Policy as the access control
      munit
    )
  )
// #json-mapper

// #servlet
lazy val servlet = project
  .in(file("servlet"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // what carries @WebServlet and the like, for discovery
    libraryDependencies ++= Seq(
      ee("scala-ee-servlet"),                // the container, and scala-ee-http: server, handlers, engines
      ee("scala-ee-servlet-json"),           // JSON bodies and problem documents
      ee("scala-ee-servlet-cdi"),            // under Scala EE CDI: servlets as beans, the server started at Startup
      ee("scala-ee-servlet-testkit") % Test, // deployments on the in-memory engine
      munit
    )
  )
// #servlet

// #jax-rs
lazy val jaxRs = project
  .in(file("jax-rs"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // @Path, @Provider and what their signatures reach
    libraryDependencies ++= Seq(
      ee("scala-ee-jax-rs"),                  // the server's runtime, with the API
      ee("scala-ee-jax-rs-json-mapper"),      // objects as JSON through the mapper, on the server and the client
      ee("scala-ee-jax-rs-validation"),       // @Valid on parameters, violations as problem documents
      ee("scala-ee-jax-rs-servlet"),          // to serve it on Scala EE Servlet
      ee("scala-ee-json-mapper-validation"),  // the mapper validates what it reads
      ee("scala-ee-jax-rs-testkit") % Test,   // the application in memory, and a client that calls it
      munit
    )
  )
// #jax-rs

// #orm
lazy val orm = project
  .in(file("orm"))
  .enablePlugins(ScalaEeReflectionPlugin, ScalaEeOrmPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // Root and Entity carry @reflect, so every entity is described
    ormRoots        := Seq("Customer", "Product", "Order").map("guides.orm." + _), // for ormValidate; by default every Root
    libraryDependencies ++= Seq(
      ee("scala-ee-orm-core"),         // Database, Session, the mapping and the query language
      ee("scala-ee-orm-sqlite-jdbc"),  // SQLite on the JVM; PostgreSQL is scala-ee-orm-jdbc
      ee("scala-ee-orm-ddl"),          // the DDL manager: migrations with a history
      ee("scala-ee-orm-validation"),   // Scala EE Validation before every save
      munit
    )
  )
// #orm

// #ui
lazy val ui = project
  .in(file("ui"))
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // the models a typed form binds carry @reflect
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-browser"),                // components, the HTML DSL, the DOM, hydration
      ee("scala-ee-ui-ssr"),                    // the same tree as HTML, on Node.js
      ee("scala-ee-ui-browser-router"),         // addresses and pages
      ee("scala-ee-ui-browser-viewport"),       // windows, notifications, overlays
      ee("scala-ee-ui-browser-controls"),       // tabs, calendar, carousel, table, grid, list
      ee("scala-ee-ui-browser-charts"),         // charts: lines, bars, or both
      ee("scala-ee-ui-browser-forms"),          // forms over a model, checked by Scala EE Validation
      ee("scala-ee-ui-browser-webauthn"),       // passkeys
      ee("scala-ee-ui-rest"),                   // calls that belong to a component
      ee("scala-ee-ui-browser-testkit") % Test, // nodes without a DOM, for tests on Node.js
      ee("scala-ee-ui-testkit") % Test,         // a clock the test moves
      munit
    )
  )
// #ui

// #ui-services
lazy val uiServices = project
  .in(file("ui-services"))
  .enablePlugins(ScalaJSPlugin, ScalaEeCdiPlugin) // the container, checked by the build
  .settings(
    reflectionScope               := ReflectionScope.Annotated,
    ReflectTest / reflectionScope := ReflectionScope.Annotated,
    cdiApplication                := true,
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-browser"),
      ee("scala-ee-ui-browser-forms"),
      ee("scala-ee-ui-ssr"),
      ee("scala-ee-ui-cdi"),                    // inject[T] in a component
      ee("scala-ee-ui-rest"),                   // calls of the server that belong to a component
      ee("scala-ee-ui-browser-webauthn"),       // passkeys
      ee("scala-ee-ui-browser-testkit") % Test,
      ee("scala-ee-cdi-testkit") % Test,
      ee("scala-ee-jax-rs-testkit") % Test,     // the server in memory
      munit
    )
  )
// #ui-services

// #ui-javafx
// OpenJFX has an artifact for each system: win, linux, linux-aarch64, mac, mac-aarch64.
val openJfxPlatform = sys.props("os.name").toLowerCase match {
  case os if os.contains("win") => "win"
  case os if os.contains("mac") => if (sys.props("os.arch") == "aarch64") "mac-aarch64" else "mac"
  case _                        => if (sys.props("os.arch") == "aarch64") "linux-aarch64" else "linux"
}

lazy val uiJavafx = project
  .in(file("ui-javafx"))
  .settings(
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-javafx-controls").excludeAll(ExclusionRule("org.openjfx")), // named below instead
      munit
    ),
    libraryDependencies ++= Seq("base", "graphics", "controls").map { module =>
      ("org.openjfx" % s"javafx-$module" % "25.0.5.1").classifier(openJfxPlatform)
    },
    Compile / run / fork         := true,                          // JavaFX starts once in a JVM
    Compile / run / javaOptions  += "--enable-native-access=ALL-UNNAMED",
    Compile / run / mainClass    := Some("guides.desktop.ShelfMain")
  )
// #ui-javafx

// #ember
lazy val ember = project
  .in(file("ember"))
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      "com.anjunar" %% "scala-ee-ui-ember-control" % "4.0.0", // the editor as a form control, with every module
      munit
    ),
    // the Markdown codec's regular expressions need ES2018
    scalaJSLinkerConfig ~= (_.withESFeatures(_.withESVersion(org.scalajs.linker.interface.ESVersion.ES2018)))
  )
// #ember

// #security
lazy val security = project
  .in(file("security"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      ee("scala-ee-security"),                 // the runtime on Servlet, with the API
      ee("scala-ee-jax-rs-servlet"),           // JAX-RS on Servlet: its SecurityContext shows the caller
      ee("scala-ee-servlet-testkit") % Test,   // the deployment in memory
      munit
    )
  )
// #security

// #websocket
lazy val websocket = project
  .in(file("websocket"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // the endpoints, and the configurators they name (@reflect)
    libraryDependencies ++= Seq(
      ee("scala-ee-websocket"),                   // endpoints on Scala EE Servlet, with the API
      ee("scala-ee-security"),                    // the caller of the handshake
      munit
    )
  )
// #websocket

// #mail
lazy val mail = project
  .in(file("mail"))
  .settings(
    libraryDependencies ++= Seq(
      ee("scala-ee-mail-smtp"),              // SMTP submission, with MIME writing and reading
      ee("scala-ee-mail-testkit") % Test,    // an SMTP server in memory, with faults on purpose
      munit
    )
  )
// #mail

// #transaction
val scalaEeTransaction = "2.0.0"

lazy val transaction = project
  .in(file("transaction"))
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // the entities and the beans
    libraryDependencies ++= Seq(
      "com.anjunar" %% "scala-ee-transaction-orm"  % scalaEeTransaction,
      "com.anjunar" %% "scala-ee-transaction-mail" % scalaEeTransaction,
      ee("scala-ee-orm-sqlite-jdbc"),
      ee("scala-ee-orm-jdbc"),            // PostgreSQL, for the second database
      ee("scala-ee-orm-ddl"),             // creates the tables, the log's too
      ee("scala-ee-orm-cdi"),             // @Transactional
      ee("scala-ee-cdi-testkit")  % Test,
      ee("scala-ee-mail-testkit") % Test, // a relay in memory, with faults
      munit
    )
  )
// #transaction

// A JVM looks for JDBC drivers once, for the first class loader that asks: a second suite on SQLite in sbt's own JVM
// (the orm module's is the first) would not find its driver.
transaction / Test / fork := true
