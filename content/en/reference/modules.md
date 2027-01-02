# Modules

Complete catalog of published artifacts across the 2.0 family ([Releases](../start/family.md#releases)). All libraries publish under `com.anjunar` for Scala 3 (`%%`); sbt plug-ins use `%`. Platform coverage defaults to [Where each member runs](../start/family.md#where-each-member-runs) unless a narrower target is noted. The [Idiomatic frontend](../start/idiomatic.md) adds seven libraries with JVM and Scala.js artifacts.

## Reflection

| Module | What it holds |
|---|---|
| `scala-ee-reflection-api` | `Reflection`, descriptors, types, annotations, interception; also for Scala Native |
| `scala-ee-reflection-runtime` | the registry and the proxy runtime; added by the plug-in |
| `scala-ee-reflection-compiler` | the generator, over the TASTy Inspector; resolved by the plug-in |
| `scala-ee-reflection-testkit` | test doubles for interceptors and proxies |
| `sbt-scala-ee-reflection` | the sbt plug-in |

## Property

| Module | What it holds |
|---|---|
| `scala-ee-property` | properties, collections, derived values, batches |
| `scala-ee-property-resolution` | the logical properties of a described class |
| `scala-ee-property-path` | typed paths through a model |
| `scala-ee-property-policy` | the Property Policy: who may read and write which property |
| `scala-ee-property-policy-cdi` | the policy's caller and session as CDI beans |
| `scala-ee-property-javafx` | properties bound to JavaFX's controls; JVM |

## CDI

| Module | What it holds |
|---|---|
| `scala-ee-annotation` | `@Priority`, `@PostConstruct`, `@PreDestroy`, shared by the family |
| `scala-ee-cdi-api` | the CDI 4.1 API in Scala types; also for Scala Native |
| `scala-ee-cdi-runtime` | the container; also for Scala Native |
| `scala-ee-cdi-testkit` | a container per test |
| `scala-ee-cdi-validator` | the deployment check `cdiValidate` runs; resolved by the plug-in |
| `sbt-scala-ee-cdi` | the sbt plug-in |

## Validation

| Module | What it holds |
|---|---|
| `scala-ee-validation` | constraints, the engine, messages in English and German |
| `scala-ee-validation-property` | constraints on Property's holders, live validation for forms |
| `scala-ee-validation-time` | the constraints on `java.time` types |
| `scala-ee-validation-extras` | check digits; `@Normalized` on the JVM |
| `scala-ee-validation-cdi` | `Validator` and `ValidatorFactory` as beans |
| `scala-ee-validation-check` | the build check `validationCheck` runs; JVM, resolved by the plug-in |
| `sbt-scala-ee-validation` | the sbt plug-in |

## JSON Mapper

| Module | What it holds |
|---|---|
| `scala-ee-json` | the JSON tree, a strict reader and the writer; only the Scala library |
| `scala-ee-json-mapper` | the mapper |
| `scala-ee-json-mapper-time` | codecs for `java.time` |
| `scala-ee-json-mapper-validation` | Validation for every object a document writes into or creates |
| `scala-ee-json-mapper-policy` | the Property Policy as the mapper's access control |
| `scala-ee-json-mapper-cdi` | the mapper as a CDI bean |
| `scala-ee-json-mapper-validation-cdi` | the validator from Validation's factory bean |
| `scala-ee-json-mapper-policy-cdi` | the request's policy session as the mapper bean's access control |

## Servlet

| Module | What it holds |
|---|---|
| `scala-ee-http` | the HTTP server, its engines, TLS, sessions, the in-memory engine |
| `scala-ee-servlet-api` | the Servlet API |
| `scala-ee-servlet` | the container: deployments, mapping, filters, listeners, error pages, multipart |
| `scala-ee-servlet-json` | `request.json`, `response.writeJson`, problem documents |
| `scala-ee-servlet-cdi` | servlets, filters and listeners as beans, request and session contexts, the server's start |
| `scala-ee-servlet-testkit` | a deployment on the in-memory engine |

## JAX-RS

| Module | What it holds |
|---|---|
| `scala-ee-jax-rs-api` | the annotations, `Response`, providers, filters and contexts |
| `scala-ee-jax-rs` | the server's runtime |
| `scala-ee-jax-rs-client` | the client: targets, invocations, calls over traits |
| `scala-ee-jax-rs-json` | the JSON tree as an entity, problem documents |
| `scala-ee-jax-rs-json-mapper` | objects as JSON through the mapper: views, entities by identity |
| `scala-ee-jax-rs-json-mapper-cdi` | from 1.2 on: `cdiValidate` finds a type the mapper cannot map |
| `scala-ee-jax-rs-validation` | `@Valid` on parameters, violations as problem documents |
| `scala-ee-jax-rs-time` | `java.time` values as parameters |
| `scala-ee-jax-rs-servlet` | the application behind a servlet |
| `scala-ee-jax-rs-cdi`, `scala-ee-jax-rs-client-cdi` | resources and providers as beans; client traits as beans |
| `scala-ee-jax-rs-testkit` | the application in memory, with a client in the same process |

## ORM

| Module | What it holds |
|---|---|
| `scala-ee-orm-api` | `Root`, `Entity`, `Ref`, `Deferred`, the annotations, the query language's expressions |
| `scala-ee-orm-core` | `Database`, `Session`, the mapping, statements, the query compiler |
| `scala-ee-orm-jdbc`, `scala-ee-orm-node` | PostgreSQL on the JVM (pgJDBC) and on Node.js (node-postgres) |
| `scala-ee-orm-sqlite`, `-sqlite-jdbc`, `-sqlite-node`, `-sqlite-browser` | SQLite: the dialect, and its source on each platform |
| `scala-ee-orm-schema`, `scala-ee-orm-ddl` | the schema model and its comparison; the schema manager |
| `scala-ee-orm-validation` | Validation before every save |
| `scala-ee-orm-cdi` | the request's session as a bean, `@Transactional` |
| `scala-ee-orm-servlet`, `scala-ee-orm-rs`, `scala-ee-orm-rs-json` | a unit of work per request; entities loaded by id in REST |
| `scala-ee-orm-json-mapper`, `scala-ee-orm-policy` | the mapper over a session; the policy's facts from the database |
| `scala-ee-orm-validator` | the mapping check `ormValidate` runs; JVM, resolved by the plug-in |
| `sbt-scala-ee-orm` | the sbt plug-in |

## Security

| Module | What it holds |
|---|---|
| `scala-ee-security-api` | the API of mechanisms and identity stores |
| `scala-ee-security` | the runtime on Servlet: `Security.install`, the filter, the registered session |
| `scala-ee-security-cdi` | the mechanism and its stores as beans, installed at the server's start |

## Mail

| Module | What it holds |
|---|---|
| `scala-ee-mail` | `Mail`, `Body`, `Mailbox`; writing and reading MIME |
| `scala-ee-mail-smtp` | `SmtpClient`; `JsseConnector` on the JVM |
| `scala-ee-mail-testkit` | an SMTP server for tests, with faults on purpose |

## Transaction

At 2.0.0, with ORM and Mail 2.0.0.

| Module | What it holds |
|---|---|
| `scala-ee-transaction` | `TransactionManager`, `Transaction`, `Participant`, `Resource`, the log's interface; `RecoveryWorker` on the JVM |
| `scala-ee-transaction-orm` | `OrmTransactions` and the log's table; `PreparedSource` for a second PostgreSQL database |
| `scala-ee-transaction-mail` | `TransactionalMailer` over Mail's `SmtpClient` |

## WebSocket

| Module | What it holds |
|---|---|
| `scala-ee-websocket-api` | the annotations, `Session`, `CloseReason`, the handshake hook |
| `scala-ee-websocket` | the protocol and the deployment on Servlet |
| `scala-ee-websocket-live` | from 1.2 on: the contract of live models and their client; the client also in the browser |
| `scala-ee-websocket-live-server` | from 1.2 on: the sources of live models and their endpoint |

## Dev

| Module | What it holds |
|---|---|
| `sbt-scala-ee-dev` | the sbt plug-in with `dev` and `bundle` |

## UI

| Module | Platforms | What it holds |
|---|---|---|
| `scala-ee-ui-core` | JVM, Scala.js | the kernel: components, their tree, the DSL's base, statements, context, i18n |
| `scala-ee-ui-browser` | Scala.js | HTML components and events, the DOM, hydration |
| `scala-ee-ui-ssr` | Scala.js | the browser's tree rendered to HTML on Node.js |
| `scala-ee-ui-forms`, `scala-ee-ui-browser-forms` | JVM, Scala.js | forms over a model, with live validation |
| `scala-ee-ui-browser-router`, `-viewport`, `-controls`, `-webauthn` | Scala.js | routes, windows, tables, grids, lists, calendar, combo box, WebAuthn |
| `scala-ee-ui-charts`, `scala-ee-ui-browser-charts` | JVM, Scala.js | from 2.1 on: axes, lines and bars as numbers; [charts](../guides/ui/charts.md) of them in a page |
| `scala-ee-ui-rest`, `scala-ee-ui-cdi` | JVM, Scala.js | REST calls a component owns; CDI beans in the tree |
| `scala-ee-ui-javafx`, `-javafx-controls`, `-javafx-richtext`, `-javafx-terminal` | JVM, native image | JavaFX's nodes and controls on the same kernel |
| `scala-ee-ui-testkit`, `scala-ee-ui-browser-testkit` | JVM, Scala.js | trees and nodes without a DOM, for tests |
| `scala-ee-ui-rules` | Scalafix | the rules that move scalajs-ui 1.1 code |

In 1.2 `scala-ee-ui-browser`, `-ssr`, `-browser-forms`, `-browser-router`, `-viewport`, `-controls`, `-webauthn` and
`-browser-testkit` are built for the JVM too, where a server renders the pages, and there are two more:

| Module | Platforms | What it holds |
|---|---|---|
| `scala-ee-ui-remote`, `scala-ee-ui-remote-testkit` | JVM | what Remote 0.9.0 is built on; 1.2.0 is their only version. Remote 0.10 has the same packages itself, so an application has one or the other |

## Remote

A library of its own on UI 2.1.0, at 2.1.0. [The guide](../guides/ui/remote.md) describes it, and what became of the modules of 0.9.0.

| Module | Platforms | What it holds |
|---|---|---|
| `scala-ee-remote` | JVM | [pages that live on the server](../guides/ui/remote.md), the program that shows them, their files |
| `scala-ee-remote-cdi` | JVM | CDI's beans and scopes in such a page |
| `scala-ee-remote-forms` | JVM | what is entered in a form over a model and not saved outlives a restart |
| `scala-ee-remote-testkit` | JVM | a page used as its user does, without a browser |

The rich text editor Ember builds on UI; its modules are listed in
[its guide](../guides/ui/ember.md#the-build).

<!-- pages: written by docsSync -->

---

[← Diagnostics](diagnostics.md) · [Contents](../SUMMARY.md) · [Background →](../background/index.md)
