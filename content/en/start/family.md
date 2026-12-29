# The family

Independently usable libraries built around one coherent design. Adopt only what the job calls for — CDI alone
in a command-line tool, ORM and Property in a worker, or the entire stack for a full-stack web application.

Scala EE 2.0 adds an [Idiomatic frontend](idiomatic.md) for annotation-free models, rules, tables and service contracts. The coordinated release is 2.0.0, with UI and Remote now at 2.0.1. Ember 4.0.0 builds on Scala EE UI 2.0.0.

## The members

[▶ The family as a live map](https://docs.anjunar.com/en/start/family#the-members "component: module-map")

A library *builds on* another when its core artifact requires it. It offers an *optional integration* when the bridge
lives in a separate artifact pulled in only by applications that use both — for example, `scala-ee-validation-property`
validates `Property` holders, and `scala-ee-jax-rs-servlet` mounts JAX-RS on Servlet.

| Member | Role in Scala EE | Jakarta EE counterpart |
|---|---|---|
| **[Reflection](../guides/reflection/index.md)** | Reads Scala 3 TASTy output at build time and emits plain Scala class descriptors, annotations, types, and proxies. The closed-world foundation for every other library. | `java.lang.reflect`, classpath scanning (Jandex), bytecode proxies |
| **[Property](../guides/property/index.md)** | Observable state (`Property`, `ListProperty`, `SetProperty`, `MapProperty`), derived values, batches, typed paths, and field-level policies. | JavaBeans properties, JavaFX properties |
| **[CDI](../guides/cdi/index.md)** | Dependency injection with CDI 4.1 semantics: beans, scopes, producers, qualifiers, events, interceptors, decorators, and portable extensions — validated in the build. | Jakarta CDI 4.1 (Weld) |
| **[Validation](../guides/validation/index.md)** | Declarative constraints, composition, groups, cascading, and cross-property rules — identical on server and browser. | Jakarta Validation (Hibernate Validator) |
| **[JSON Mapper](../guides/json-mapper/index.md)** | Typed views, two-phase merges into existing objects, RFC 9457 error collection, and mandatory per-property access control. | Jakarta JSON Binding & Processing (Yasson, Jackson) |
| **[Servlet](../guides/servlet/index.md)** | Undertow-shaped HTTP server and Servlet 6.1 container in idiomatic Scala: servlets, filters, listeners, sessions, and non-blocking async. | Jakarta Servlet 6.1 (Undertow) |
| **[JAX-RS](../guides/jax-rs/index.md)** | Jakarta REST resources, providers, filters, exception mappers, and typed trait clients shared between server and browser. | Jakarta REST 4.0 (RESTEasy) |
| **[ORM](../guides/orm/index.md)** | Aggregate persistence on PostgreSQL and SQLite with typed Scala queries, single-statement saves, built-in i18n, and DDL migrations. | Jakarta Persistence (Hibernate) |
| **[Security](../guides/security/index.md)** | Pluggable HTTP authentication mechanisms and identity stores wired cleanly into Servlet requests and JAX-RS `SecurityContext`. | Jakarta Security (Soteria) |
| **[Mail](../guides/mail/index.md)** | Immutable MIME messages and TLS-first SMTP submission returning explicit retryable outcomes instead of opaque exceptions. | Jakarta Mail (Angus Mail) |
| **[Transaction](../guides/transaction/index.md)** | One transaction over the ORM's database, mail and a second database: two-phase commit, a log beside the application's tables, and recovery after a crash. | Jakarta Transactions (Narayana) |
| **[WebSocket](../guides/websocket/index.md)** | Annotated RFC 6455 server endpoints layered directly over Servlet's protocol upgrade seam. | Jakarta WebSocket |
| **[UI](../guides/ui/index.md)** | One fine-grained Property component kernel: render HTML on Node.js, hydrate in the browser, or build native JavaFX scenes. Powers this site. | Jakarta Faces, plus external JS frameworks |
| **[Idiomatic](idiomatic.md)** | Typed definitions for immutable models, validation, ORM queries, service modules and contracts on the existing engines. | |
| **[Remote](../guides/ui/remote.md)** | Pages and their handlers on the server, with a browser that displays them over WebSocket. | |

## Where each member runs

Every library runs on the JVM. **Native image** denotes GraalVM `native-image` with zero reachability metadata;
**Node.js** and **Browser** denote Scala.js compiled to JavaScript or WebAssembly.

| Member | JVM | Native image | Node.js | Browser |
|---|---|---|---|---|
| Reflection | yes | yes | yes | yes |
| Property | yes | yes | yes | yes |
| CDI | yes | yes | yes | yes |
| Validation | yes | yes | yes | yes |
| JSON Mapper | yes | yes | yes | yes |
| Servlet | yes | yes | yes | – |
| JAX-RS | yes | yes | yes | client |
| ORM | yes | yes | yes | via SQLite |
| Security | yes | yes | yes | – |
| Mail | yes | – | yes | – |
| Transaction | yes | – | yes | – |
| WebSocket | yes | yes | yes | – |
| UI | JavaFX; SSR with 1.2 | JavaFX; SSR with 1.2 | SSR | yes |
| Remote | yes | – | – | shows the pages |

A dash (`–`) marks a platform the library does not target or has not been verified on; Security inside a GraalVM native
image is verified end to end by the [tutorial's blog](../tutorial/platforms.md). Reflection and CDI also publish
artifacts for Scala Native; Mail builds for it too, but is not published for it.

## How the members fit together

Because the libraries share one data model and one build-time descriptor registry, domain classes pass through
every layer untouched:

1. **The model** stores state in `Property` holders with validation constraints as annotations, described at compile
   time by **Reflection**.
2. **JSON Mapper**, **Validation**, and **ORM** inspect the same logical properties through one resolution layer — no
   DTO copies, no parallel schemas.
3. **A REST contract** is a Scala trait annotated with **JAX-RS** whose methods accept and return domain types. The
   server's resource implements the trait, **CDI** injects its dependencies, and **Servlet** serves HTTP.
4. **The browser** compiles the identical model and contract via Scala.js. **UI** forms bind to the model's properties
   with live constraint feedback, and typed client calls serialize straight over JSON.

The [quickstart](quickstart.md) builds this exact loop in minimal form.

## Releases

Scala EE uses the coordinated version **2.0.0** for its libraries and build plug-ins under `com.anjunar`, including Dev and Idiomatic. UI and Remote have compatible **2.0.1** updates. Ember **4.0.0** builds on Scala EE UI 2.0.0. All are MIT licensed.

The repository [anjunar/scala-ee](https://github.com/anjunar/scala-ee) is the family’s entry on GitHub and links each individual library. [What 2.0 brings](next.md) covers the additions and the [Idiomatic frontend](idiomatic.md) explains the new Scala-oriented APIs.

<!-- pages: written by docsSync -->

---

[← Quickstart](quickstart.md) · [Contents](../SUMMARY.md) · [What 2.0 brings →](next.md)
