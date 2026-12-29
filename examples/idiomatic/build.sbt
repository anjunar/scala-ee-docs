import org.scalajs.linker.interface.ModuleKind

val scala3 = "3.9.0"
val scalaEe = "2.0.0"

ThisBuild / scalaVersion := scala3
ThisBuild / organization := "example"

def ee(artifact: String) = "com.anjunar" %% artifact % scalaEe

lazy val tasks = projectMatrix
  .in(file("tasks"))
  .withId("tasks")
  .enablePlugins(ScalaEeValidationPlugin, ScalaEeOrmPlugin, ScalaEeCdiPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated,
    cdiApplication := true,
    libraryDependencies ++= Seq(
      ee("scala-ee-idiomatic-validation"), ee("scala-ee-idiomatic-orm"),
      ee("scala-ee-idiomatic-cdi"), ee("scala-ee-idiomatic-rs"), ee("scala-ee-idiomatic-json"),
      ee("scala-ee-jax-rs-testkit"), ee("scala-ee-jax-rs-json-mapper"),
      ee("scala-ee-ui-browser-forms"), ee("scala-ee-ui-ssr")
    )
  )
  .jvmPlatform(scalaVersions = Seq(scala3), settings = Seq(
    libraryDependencies += ee("scala-ee-orm-sqlite-jdbc")
  ))
  .jsPlatform(scalaVersions = Seq(scala3), settings = Seq(
    libraryDependencies += ee("scala-ee-orm-sqlite-node"),
    scalaJSUseMainModuleInitializer := true,
    scalaJSLinkerConfig ~= (_.withModuleKind(ModuleKind.CommonJSModule))
  ))
