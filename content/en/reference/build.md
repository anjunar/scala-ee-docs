# Build plug-ins

Four libraries provide sbt plug-ins that shift reflection and deployment checks into the build: **Reflection** emits
static class descriptors, **CDI** validates the dependency graph, **Validation** verifies constraints and message keys,
and **ORM** checks entity mappings and previews schema migrations. Add them in `project/plugins.sbt` and enable them
explicitly per module.

| Plug-in | Coordinates | Enable with | Needs |
|---|---|---|---|
| `ScalaEeReflectionPlugin` | `"com.anjunar" % "sbt-scala-ee-reflection"` | `.enablePlugins(ScalaEeReflectionPlugin)` | |
| `ScalaEeCdiPlugin` | `"com.anjunar" % "sbt-scala-ee-cdi"` | `.enablePlugins(ScalaEeCdiPlugin)` | Reflection's, which it enables |
| `ScalaEeValidationPlugin` | `"com.anjunar" % "sbt-scala-ee-validation"` | `.enablePlugins(ScalaEeValidationPlugin)` | Reflection's, which it enables |
| `ScalaEeOrmPlugin` | `"com.anjunar" % "sbt-scala-ee-orm"` | `.enablePlugins(ScalaEeOrmPlugin)` | Reflection's, enabled beside it |

The plug-ins of Reflection, CDI and Validation add their member's library modules to `libraryDependencies`, in the
plug-in's own version; the `…ManagedDependencies` and `…Version` keys change that. The ORM's plug-in resolves only its
checker, so an application adds the ORM's modules itself. The [quickstart](../start/quickstart.md) shows a whole
build.

## Reflection

| Key | Kind | Default | What it does |
|---|---|---|---|
| `reflectionScope` | setting | `ReflectionScope.All` | Which classes are described: `All`, or `Annotated` (the roots that carry `@reflect` or a framework annotation, and what their signatures reach). The family's builds use `Annotated`. |
| `reflectionInclude` | setting | empty (every class) | Globs over full class names that may be described (`*` within a segment, `**` across). |
| `reflectionExclude` | setting | empty | Globs over full class names that are never described. |
| `reflectionAdopt` | setting | empty | Classes of dependencies to describe in this module, as globs; not those a dependency describes itself. |
| `reflectionProxyShapes` | setting | empty | Proxy shapes known only when the application is assembled: lists of trait names, or one class name. |
| `reflectionStrict` | setting | `false` | Warnings of the generator fail the build. |
| `reflectionModuleList` | setting | `true` on Scala.js and Scala Native | Generates the list of metadata modules a linked program loads. |
| `reflectionKeepGeneratedTasty` | setting | `false` | Keeps the TASTy files of the generated classes in the JAR, for MiMa and TASTy-MiMa. |
| `reflectionFork` | setting | `SCALA_EE_REFLECTION_FORK=true` | Runs the generator in a forked JVM instead of a cached class loader. |
| `reflectionVersion` | setting | the plug-in's | The version of `scala-ee-reflection-api`, `-runtime` and the generator. |
| `reflectionManagedDependencies` | setting | `true` | Adds the api, the runtime and the generator as dependencies. |
| `reflectionGenerate` | task | | Runs the generator; part of `compile`, cached on its inputs. |
| `reflectionReport` | task | | Writes a report of the module's metadata: the classes described, what was left out and why, sizes. |

## CDI

| Key | Kind | Default | What it does |
|---|---|---|---|
| `cdiApplication` | setting | `false` | Marks the module that assembles a deployment; only there are deployment problems (C2xx) checked. |
| `cdiValidate` | task | | Validates the deployment in a forked JVM, cached on the run-time class path; logs the problems and reports them to an IDE. |
| `cdiValidateOn` | setting | `Set("test", "package", "run")` | The tasks of an application module that run `cdiValidate` first; `bspCompile` adds it to an IDE's build. |
| `cdiStrict` | setting | `false` | Warnings fail `cdiValidate`. |
| `cdiReport` | task | | Writes the deployment report: the diagnostics and every bean. |
| `cdiProxyShapes` | setting | empty | Client proxy shapes known only at assembly, passed to `reflectionProxyShapes`. |
| `cdiVersion` | setting | the plug-in's | The version of `scala-ee-cdi-api`, `-runtime` and the validator. |
| `cdiManagedDependencies` | setting | `true` | Adds the api, the runtime and the validator as dependencies. |

## Validation

| Key | Kind | Default | What it does |
|---|---|---|---|
| `validationCheck` | task | | The build check: diagnostics V101 to V301; fails on errors and returns the report. |
| `validationCheckAuto` | setting | `true` | Runs `validationCheck` before `test` and `packageBin`. |
| `validationCheckReport` | setting | `target/validation-check/<module>.txt` | Where the check writes its report. |
| `validationCheckJavaOptions` | setting | `Seq("-Xss4m")` | JVM options of the check's forked JVM. |
| `validationDefaultLocale` | setting | `"en"` | The factory's default locale, in which every message key must resolve (V207). |
| `validationMessages` | task | | Generates the catalog object from `ValidationMessages*.properties`. |
| `validationMessagesDirectories` | setting | the resource directories of `Compile` | Where the properties files are read from. |
| `validationMessagesPackage` | setting | from `organization` and `name` | The package of the generated catalog object. |
| `validationMessagesObject` | setting | `"ValidationMessages"` | The name of the generated catalog object. |
| `validationEsVersion` | task | read from the module's Scala.js rows | The ECMAScript version the module links for, for V111. |
| `validationVersion` | setting | the plug-in's | The version of `scala-ee-validation` and the check. |
| `validationManagedDependencies` | setting | `true` | Adds `scala-ee-validation` as a dependency. |

## ORM

| Key | Kind | Default | What it does |
|---|---|---|---|
| `ormValidate` | task | | Checks the mapping of every root in a forked JVM, without a database; fails on any finding (ORM001 to ORM009). |
| `ormValidateOn` | setting | empty | The tasks that run `ormValidate` first: `test`, `package`. |
| `ormRoots` | setting | empty (every concrete `Root`) | The root classes to check, by full name. |
| `ormVerify` | task | | `ormValidate`, then every statement of every root prepared against `ormVerifyUrl` and the schema compared (ORM101, ORM102). |
| `ormVerifyUrl` | setting | `SCALA_EE_ORM_URL` | The JDBC URL of `ormVerify` and `ormMigrationPreview`. |
| `ormMigrationPreview` | task | | What the schema manager would do on `ormVerifyUrl`: status, changes, statements and what blocks them; changes nothing. |
| `ormMigrationSettings` | setting | `None` | An object of the application that extends `MigrationSettings`, whose options the preview plans with. |
| `ormVersion` | setting | the plug-in's | The version of `scala-ee-orm-validator`. |
| `ormManagedDependencies` | setting | `true` | Resolves the validator. |

The codes these checks report are listed under [diagnostics](diagnostics.md).

<!-- pages: written by docsSync -->

---

[← Annotations](annotations.md) · [Contents](../SUMMARY.md) · [Diagnostics →](diagnostics.md)
