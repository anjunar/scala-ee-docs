# A blog, step by step

Walk through a complete production-shaped application built on Scala EE: a bilingual blog with PostgreSQL aggregates,
authenticated editors, a live Markdown rich-text editor, and server-rendered pages hydrated in the browser.

## The application

The blog is pure Scala 3 from database schema to browser DOM. One shared codebase compiles to three server runtimes —
Node.js (WebAssembly + JSPI), HotSpot JVM, and a GraalVM native image — while the browser shares the domain model and
REST contract traits verbatim.

The complete build is [examples/blog](https://github.com/anjunar/scala-ee-docs/tree/master/examples/blog) on GitHub, and
the application on its own is [scala-ee-blog-projekt](https://github.com/anjunar/scala-ee-blog-projekt). Every excerpt across these nine chapters is extracted directly from it and
compiled, CDI-validated, and Scala.js-linked whenever the documentation is checked.

| Module | Platforms | Responsibilities |
|---|---|---|
| `model` | JVM, Scala.js | Aggregate roots, wire transfer classes, validation rules, and JAX-RS contract traits |
| `backend` | JVM (and native image), Node.js | CDI beans, REST resources, ORM queries, security, SMTP mail, and SSR entry point |
| `frontend` | Browser, Node.js | UI components, router, reactive forms, Ember editor, and i18n catalogues |

## The chapters

1. **[The model](model.md)** — Posts, translations, tags, accounts, and media modeled as `Property` roots with shared
   validation constraints and typed `Ref` references.
2. **[The database](database.md)** — Wiring `Database` as a CDI bean, running `DdlManager` schema migrations, opening a
   unit of work per request, and writing typed Scala queries.
3. **[The REST contracts](rest.md)** — One shared trait per resource implemented on the server and called from the
   browser, bean query parameters, and automatic entity loading by path ID.
4. **[JSON](json.md)** — Server vs. browser mapper rules, server-controlled read-only members, entity resolution,
   optimistic version checks, and RFC 9457 conflict responses.
5. **[Accounts](accounts.md)** — Session authentication with Scala EE Security, constant-time password verification,
   and transactional registration/reset emails via Scala EE Mail.
6. **[Who may do what](permissions.md)** — Role enforcement, server-driven hypermedia links (`$links`), constant-time
   CSRF protection, and when to reach for the Property Policy.
7. **[The pages](pages.md)** — Reactive lists, typed routing, forms bound directly to `BlogPost`, `scalajs-ember`
   Markdown editing, and live locale switching.
8. **[Rendering on the server](server-rendering.md)** — Rendering the same UI tree to HTML on Node.js, embedding the
   initial API snapshot, and hydrating seamlessly in the browser.
9. **[Three platforms](platforms.md)** — Compiling the exact same server for Node.js, JVM, and GraalVM Native Image,
   plus head-to-head benchmark numbers.

Prefer a minimal fifteen-minute starting point? Start with the [quickstart](../start/quickstart.md). Looking for deep
recipes on a single library? Jump into the [guides](../guides/index.md).

<!-- pages: written by docsSync -->

---

[← Scala EE 2.0 and the Idiomatic frontend](../start/idiomatic.md) · [Contents](../SUMMARY.md) · [1. The model →](model.md)
