# Scala EE

Jakarta EE's architecture, re-engineered for Scala 3: dependency injection, validation, JSON binding, REST, persistence,
and a reactive user interface in one composable family of thirteen libraries — compiling unchanged for the JVM, GraalVM
native images, Node.js, and the browser.

[▶ New: Scala EE Remote, pages that live on the server](https://docs.anjunar.com/en "component: remote-spotlight")

[▶ Verified architecture and benchmark metrics](https://docs.anjunar.com/en "component: home-metrics")

## One model, end to end

In most enterprise stacks, a single domain concept gets rewritten four times: a persistence entity, a JSON DTO, an
OpenAPI contract, and a browser form schema. Scala EE collapses those layers onto one Scala 3 class whose fields are
observable `Property` values and one shared REST trait.

[▶ Explore how each layer reads the shared model and contract](https://docs.anjunar.com/en#one-model-end-to-end "component: architecture-flow")

Every annotation in that model is ordinary Scala. The server implements `TasksApi`; the browser compiles the same file
with Scala.js, binds a form directly to `Task`, validates against `@NotBlank` and `@Size` on every keystroke, and calls
the endpoint with full compiler checking.

## What it is

Scala EE preserves the mental model a Jakarta EE architect already trusts — CDI beans and scopes, Jakarta Validation
constraints, Jakarta REST resources, servlets, and persistence — while replacing Java's runtime machinery and legacy
types with idiomatic Scala 3: `Option` instead of `null`, `Future` instead of `CompletionStage`, immutable values, and
Scala annotations exclusively.

A single architectural decision underpins the entire stack. **Scala EE Reflection** runs as a build plug-in, inspects
Scala 3 TASTy files during compilation, and emits plain Scala descriptors and proxies. At run time, nothing calls
`java.lang.reflect`, nothing scans the classpath, and nothing synthesizes bytecode. Three consequences follow:

- **One codebase, four runtimes.** Deploy to the JVM (JDK 25 virtual threads), compile to a GraalVM native image with
  zero reachability metadata, run on Node.js via WebAssembly + JSPI, or target the browser with Scala.js.
- **Deployment errors move into the build.** An unsatisfied CDI bean, two colliding REST routes, an invalid ORM mapping,
  or a constraint on an incompatible type fails `sbt test` with a stable diagnostic code and source location — before
  the server ever starts.
- **Closed-world security and predictability.** Every bean, resource, serializer binding, and proxy shape is fixed at
  compile time. Untrusted JSON can never name an arbitrary class to instantiate, and cold startup stays predictable.

## The family

[▶ The family as a live map](https://docs.anjunar.com/en#the-family "component: module-map")

Every member is an independently versioned library with a minimal dependency footprint. Adopt CDI alone in a CLI tool,
pair ORM with Property in a background worker, or combine the full stack for a server-rendered web application.
[The family](start/family.md) maps each library to its Jakarta EE counterpart and target platforms.

## Where to start

- **[Quickstart](start/quickstart.md)** — Go from an empty directory to a validated REST server, a live browser UI, and
  an in-process contract test in ~15 minutes.
- **[The family](start/family.md)** — All thirteen libraries side by side: what each replaces, how they compose, and where
  each one runs.
- **[What 1.2 brings](start/next.md)** — What is new and what is still to come: `sbt dev`, live data, pages as a
  contract, pages that live on the server.
- **[Scala EE Remote](guides/ui/remote.md)** — New, as a preview: components, handlers and data stay on the server, and the
  browser only shows the page. One project for the JVM, without Scala.js and without a REST interface for its own pages.
- **[Tutorial](tutorial/index.md)** — Build a complete multi-language blog across nine chapters: aggregates, migrations,
  permissions, SSR, and three server runtimes.
- **[Guides](guides/index.md)** — Deep, task-focused documentation and verified recipes for every library, plus 52
  pages on the user interface and rich text.
- **[Reference](reference/index.md)** — Authoritative lookup tables for every annotation, sbt plug-in setting,
  diagnostic code, and published artifact.
- **[Background](background/index.md)** — The engineering decisions behind the stack, head-to-head platform benchmarks,
  and a candid comparison with Jakarta EE.

<!-- pages: written by docsSync -->

---

[Contents](SUMMARY.md) · [Quickstart →](start/quickstart.md)
