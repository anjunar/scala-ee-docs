# Scala EE Docs

**Jakarta EE's architecture, re-engineered from first principles for Scala 3** — dependency injection, validation, JSON
binding, REST, persistence, transactions, security, WebSockets, mail, and a reactive UI in one composable family of
thirteen libraries. One codebase compiles for the **JVM**, **GraalVM native images** (zero reachability metadata),
**Node.js** (Wasm + JSPI), and the **browser** (Scala.js).

Read the live site at **[docs.anjunar.com](https://docs.anjunar.com/en)** (with interactive examples, live rich-text
editors, dependency explorer, and benchmarks), or browse every page directly here on GitHub via
**[Contents](content/en/SUMMARY.md)**. The family's entry on GitHub, with a link to every library, is
**[anjunar/scala-ee](https://github.com/anjunar/scala-ee)**.

> **New: [Scala EE Remote](content/en/guides/ui/remote.md), pages that live on the server.** Components, handlers and data
> stay next to the database, and the browser only shows the page: one project for the JVM, without Scala.js and without a
> REST interface for its own pages. A preview, [scala-ee-remote](https://github.com/anjunar/scala-ee-remote) 0.10.1.

---

## Why it feels different

One architectural decision powers the entire stack: **`scala-ee-reflection` reads Scala 3 TASTy files during compilation
and emits plain Scala descriptors and proxies.** There is no `java.lang.reflect`, no classpath scanning, and no runtime
bytecode generation.

Write a model and a REST contract once in a shared module:

```scala
@reflect
class Task:
  @NotBlank @Size(max = 80)
  val title = Property("")
  val done  = Property(false)

@Path("/tasks")
trait TasksApi:
  @GET  @Produces("application/json")
  def list(): Future[Seq[Task]]

  @POST @Consumes("application/json") @Produces("application/json")
  def add(task: Task): Future[Task]
```

From those 13 lines:

* **CDI & Validation** check your dependency graph, constraints, and REST contracts during `sbt test` — before a process
  ever boots.
* **JSON Mapper & ORM** read and write the exact same `Property` fields, enforcing per-property authorization and saving
  aggregates in a single version-guarded SQL statement.
* **JAX-RS & UI** share `TasksApi` and `Task` across server and browser: the server implements the trait, the browser
  calls it with full compiler checking, and UI forms validate against the exact same annotations as the user types.

---

## Start here

| Path | What you get |
|---|---|
| **[Overview](content/en/index.md)** | The core thesis, verified numbers, and interactive architecture map |
| **[Quickstart](content/en/start/quickstart.md)** | Empty directory to full-stack REST server, browser UI, and contract test (~15 min) |
| **[The family](content/en/start/family.md)** | All 13 libraries, their Jakarta EE counterparts, and the platform support matrix |
| **[What 1.2 brings](content/en/start/next.md)** | What is written and not released yet, page by page, and how to try it now |
| **[Tutorial](content/en/tutorial/index.md)** | A real multi-language blog in nine chapters — from aggregates to three server runtimes |
| **[Background](content/en/background/index.md)** | [Architectural decisions](content/en/background/decisions.md), [measured benchmarks](content/en/background/platforms.md), and [Scala EE beside Jakarta EE](content/en/background/jakarta-ee.md) |
| **[Reference](content/en/reference/index.md)** | [Annotations](content/en/reference/annotations.md), [build plug-ins](content/en/reference/build.md), [diagnostic codes](content/en/reference/diagnostics.md), and [modules](content/en/reference/modules.md) |

---

## The thirteen libraries

### Foundation

| Library | Repository | Role |
|---|---|---|
| **[Reflection](content/en/guides/reflection/index.md)** | [scala-ee-reflection](https://github.com/anjunar/scala-ee-reflection) | Build-time TASTy class descriptors, Scala types, and generated source proxies |
| **[Property](content/en/guides/property/index.md)** | [scala-ee-property](https://github.com/anjunar/scala-ee-property) | Observable state, typed paths, and [the Property Policy](content/en/guides/property/policy.md) for field-level access control |
| **[CDI](content/en/guides/cdi/index.md)** | [scala-ee-cdi](https://github.com/anjunar/scala-ee-cdi) | CDI 4.1 beans, scopes, producers, events, and interceptors — validated at build time |
| **[Validation](content/en/guides/validation/index.md)** | [scala-ee-validation](https://github.com/anjunar/scala-ee-validation) | Single-source constraints and cross-property rules on both server and browser |
| **[JSON Mapper](content/en/guides/json-mapper/index.md)** | [scala-ee-json-mapper](https://github.com/anjunar/scala-ee-json-mapper) | Views, two-phase merges into existing objects, RFC 9457 problems, and property policies |

### Server and data

| Library | Repository | Role |
|---|---|---|
| **[Servlet](content/en/guides/servlet/index.md)** | [scala-ee-servlet](https://github.com/anjunar/scala-ee-servlet) | Undertow-inspired HTTP server and Servlet 6.1 container on JVM, Native Image, and Node.js |
| **[JAX-RS](content/en/guides/jax-rs/index.md)** | [scala-ee-jax-rs](https://github.com/anjunar/scala-ee-jax-rs) | Jakarta REST resources and typed trait clients shared between server and browser |
| **[ORM](content/en/guides/orm/index.md)** | [scala-ee-orm](https://github.com/anjunar/scala-ee-orm) | Aggregate persistence on PostgreSQL and SQLite, typed Scala queries, and built-in DDL migrations |
| **[Security](content/en/guides/security/index.md)** | [scala-ee-security](https://github.com/anjunar/scala-ee-security) | HTTP authentication mechanisms and identity stores wired into Servlet and JAX-RS |
| **[WebSocket](content/en/guides/websocket/index.md)** | [scala-ee-websocket](https://github.com/anjunar/scala-ee-websocket) | Annotated RFC 6455 server endpoints over Servlet upgrade |
| **[Mail](content/en/guides/mail/index.md)** | [scala-ee-mail](https://github.com/anjunar/scala-ee-mail) | Pure-Scala MIME messages and TLS-first SMTP submission with explicit retry outcomes |
| **[Transaction](content/en/guides/transaction/index.md)** | [scala-ee-transaction](https://github.com/anjunar/scala-ee-transaction) | One transaction over the database, mail and a second database, with a log and recovery after a crash |

### User interface

| Library | Repository | Role |
|---|---|---|
| **[UI](content/en/guides/ui/index.md)** | [scala-ee-ui](https://github.com/anjunar/scala-ee-ui) | 31 pages: fine-grained Property UI kernel for Browser, Node.js SSR, and JavaFX |
| **[Rich text](content/en/guides/ui/ember.md)** | [scala-ee-ui-ember](https://github.com/anjunar/scala-ee-ui-ember)| 21 pages with live editors for `Ember 3.8` |

### Complete example application

* **[Scala EE Blog](https://github.com/anjunar/scala-ee-blog-projekt)** — full-stack reference application (PostgreSQL,
  i18n, Markdown editor, SSR + hydration, benchmarked across JVM, GraalVM Native Image, and Node.js Wasm/JSPI).

---

## Compiled, verified examples

Every Scala and sbt block across all documentation pages is extracted directly from real builds in this repository,
compiled and tested on every check — no page can drift out of sync with the libraries:

* [`examples/quickstart`](examples/quickstart) — the quickstart's shared model/contract, server, browser app, and tests
* [`examples/guides`](examples/guides) — dedicated compiled modules and test suites for every guide
* [`examples/blog`](examples/blog) — the complete nine-chapter tutorial application
* [`examples/ui-remote`](examples/ui-remote) — an application whose pages live on the server, on Scala EE Remote
* [`examples/next`](examples/next) — what the pages show of 1.2, against snapshots of the libraries that are not released yet

## Working on the docs

See [CONTRIBUTING.md](CONTRIBUTING.md) for the authoring workflow, snippet verification (`sbt docsCheck`), and site
development (`sbt assets`, `npm run serve`, `npm run check`). The documentation site itself is built with Scala EE UI.

## Licence

[MIT](LICENSE), matching the entire Scala EE family.
