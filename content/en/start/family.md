# The family

Twelve libraries that share one way of working. Each has a release of its own, and an application takes the ones it
needs: a command line tool may use CDI alone, a web application most of them.

## The members

[▶ The family as a live map](https://docs.anjunar.com/en/start/family#the-members "component: module-map")

A member *builds on* another when its core needs it. It *has a module for* another when the two fit together through
an artifact of its own, which only an application that uses both depends on: Validation checks Property's holders
through `scala-ee-validation-property`, JAX-RS runs on Servlet through `scala-ee-jax-rs-servlet`.

| Member | What it is | In Jakarta EE's place |
|---|---|---|
| Reflection | Reads the compiler's output at build time and generates descriptions of classes, members, annotations and types, and proxies, as Scala code. Everything else finds your classes through it. | `java.lang.reflect`, class path scanning, bytecode generation |
| Property | Observable state: `Property`, `ListProperty`, `SetProperty`, `MapProperty`, derived values, batches. The model's fields are properties, so a form, the JSON mapper and the ORM see every change. | JavaBeans properties, JavaFX properties |
| CDI | A container with CDI 4.1's concepts: beans, scopes, producers, events, interceptors, decorators, portable extensions. The build validates the deployment. | CDI 4.1 (Weld) |
| Validation | Constraints on properties with Jakarta Validation's model: composition, groups, cascading, messages. The same constraints run on the server and in the browser. | Jakarta Validation (Hibernate Validator) |
| JSON Mapper | Binds described classes to JSON: views, merging a document into an existing object, problems by member, access control per property. | JSON Binding |
| Servlet | An HTTP server and a servlet container with Servlet 6.1's API in Scala types: servlets, filters, listeners, sessions, asynchronous requests. | Jakarta Servlet (Undertow) |
| JAX-RS | Jakarta REST: resources, providers, filters, exception mappers, and a client with proxies over traits. One trait is the contract for server and browser. | Jakarta REST 4.0 (RESTEasy) |
| ORM | Aggregates of property-based classes on PostgreSQL and SQLite, with a typed query language and a schema manager. An ordinary operation is one SQL statement. | Jakarta Persistence (Hibernate) |
| Security | HTTP authentication mechanisms and identity stores on Servlet; the caller in Servlet's request and in JAX-RS's `SecurityContext`. | Jakarta Security (Soteria) |
| Mail | MIME messages and SMTP submission, with an outcome a retrying worker can act on. | Jakarta Mail |
| WebSocket | Annotated WebSocket endpoints (RFC 6455) on Servlet. | Jakarta WebSocket |
| UI | One component kernel on Property: the same DSL renders HTML on the server, hydrates it in the browser, and builds JavaFX scenes. This site is written in it. | Faces, and the JavaScript frameworks beside a Jakarta EE server |

## Where each member runs

Every member runs on the JVM. *Native image* means GraalVM's `native-image` without reachability metadata; *Node.js*
and *browser* mean Scala.js, linked to JavaScript or to WebAssembly.

| Member | JVM | Native image | Node.js | Browser |
|---|---|---|---|---|
| Reflection | yes | yes | yes | yes |
| Property | yes | yes | yes | yes |
| CDI | yes | yes | yes | yes |
| Validation | yes | yes | yes | yes |
| JSON Mapper | yes | yes | yes | yes |
| Servlet | yes | yes | yes | – |
| JAX-RS | yes | yes | yes | the client |
| ORM | yes | yes | yes | over SQLite |
| Security | yes | yes | yes | – |
| Mail | yes | – | yes | – |
| WebSocket | yes | yes | yes | – |
| UI | JavaFX | JavaFX | server rendering | yes |

A dash is a platform the member does not address or is not checked on; Security in a native image is checked by the
[tutorial's blog](../tutorial/platforms.md). Reflection, CDI and Mail are also built for Scala Native.

## How the members fit together

The members are written for each other, and the same few classes of yours pass through all of them:

1. **The model** is a class whose fields are properties, with constraints as annotations. Reflection describes it.
2. **The JSON mapper** reads and writes it, **Validation** checks it, the **ORM** stores it: all three look at the same
   properties, so none needs a copy of the model in its own form.
3. **A REST contract** is a trait with JAX-RS's annotations whose methods take and return the model. The server's
   resource class implements the trait; **CDI** creates it and gives it its dependencies; **Servlet** serves it.
4. **The browser** compiles the same model and the same trait with Scala.js. A form of **UI** binds to the model's
   properties and shows the violations of its constraints; a call through the trait sends the object as JSON.

The [quickstart](quickstart.md) builds exactly this, in its smallest form.

## Releases

The first eight members, Reflection, Property, CDI, Validation, the JSON mapper, Servlet, JAX-RS and UI, are released
as 1.0 on Maven Central, under the organisation `com.anjunar` and the MIT licence. The ORM, Security, Mail and
WebSocket have no release yet.

These pages describe the 1.1 line, which every member's main branch builds and which is not on Maven Central yet.
Their examples are compiled and tested against it with every build of this site.

> [!NOTE]
> Until 1.1 is released, its artifacts come from the local Ivy repository: each member's repository publishes them
> there from its sources. The examples' builds name the version once, so that the release changes one line.

<!-- pages: written by docsSync -->

---

[← Quickstart](quickstart.md) · [Contents](../SUMMARY.md) · [A blog, step by step →](../tutorial/index.md)
