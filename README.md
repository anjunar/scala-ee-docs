# Scala EE Docs

The documentation of [Scala EE](content/en/index.md), Jakarta EE's concepts for Scala 3: dependency injection, validation,
REST, persistence and a user interface, as one family of libraries for the JVM, GraalVM native images and JavaScript
engines.

You can read all of it here on GitHub: **[Contents](content/en/SUMMARY.md)** lists every page, and the links below a page
lead to the next one.

## Repositories:

[CDI](https://github.com/anjunar/scala-ee-cdi)
[JAX-RS](https://github.com/anjunar/scala-ee-jax-rs)
[JSON-Mapper](https://github.com/anjunar/scala-ee-json-mapper)
[Mail](https://github.com/anjunar/scala-ee-mail)
[ORM](https://github.com/anjunar/scala-ee-orm)
[Property](https://github.com/anjunar/scala-ee-property)
[Reflection](https://github.com/anjunar/scala-ee-reflection)
[Security](https://github.com/anjunar/scala-ee-security)
[Servlet](https://github.com/anjunar/scala-ee-servlet)
[UI](https://github.com/anjunar/scala-ee-ui)
[Validation](https://github.com/anjunar/scala-ee-validation)
[WebSocket](https://github.com/anjunar/scala-ee-websocket)

## Example Project:
[Blog](https://github.com/anjunar/scala-ee-blog-projekt)

## Start here

* **[Quickstart](content/en/start/quickstart.md)**: from an empty directory to a REST endpoint with a page that calls it, in about fifteen minutes
* **[The family](content/en/start/family.md)**: the members one by one: what each is, what it stands in for, where it runs
* **[Tutorial](content/en/tutorial/index.md)**: a blog in nine chapters, from the model to the three platforms

## Guides

| Foundation | |
|---|---|
| [Reflection](content/en/guides/reflection/index.md) | what the compiler knows about your classes, as ordinary Scala code |
| [Property](content/en/guides/property/index.md) | observable state, and [the Property Policy](content/en/guides/property/policy.md): who may read and write which member |
| [CDI](content/en/guides/cdi/index.md) | beans, scopes, events and interceptors, checked by the build |
| [Validation](content/en/guides/validation/index.md) | constraints on the model, the same on the server and in the browser |
| [JSON Mapper](content/en/guides/json-mapper/index.md) | JSON from the model and back |

| Server and data | |
|---|---|
| [Servlet](content/en/guides/servlet/index.md) | the HTTP server and the servlet API |
| [JAX-RS](content/en/guides/jax-rs/index.md) | REST: a contract is a trait, the server implements it, the browser calls it |
| [ORM](content/en/guides/orm/index.md) | aggregates in PostgreSQL and SQLite, queries in typed Scala |
| [Security](content/en/guides/security/index.md), [WebSocket](content/en/guides/websocket/index.md), [Mail](content/en/guides/mail/index.md) | signing in, sockets, messages |

| User interface | |
|---|---|
| [UI](content/en/guides/ui/index.md) | 30 pages: components, forms, tables, routes, rendering on the server, JavaFX |
| [Rich text](content/en/guides/ui/ember.md) | 21 pages on the editor scalajs-ember 2.0 |

## Reference and background

* **[Reference](content/en/reference/index.md)**: [annotations](content/en/reference/annotations.md), [build plug-ins](content/en/reference/build.md), [diagnostic codes](content/en/reference/diagnostics.md), [modules](content/en/reference/modules.md)
* **[Background](content/en/background/index.md)**: [the decisions](content/en/background/decisions.md), [the platforms measured](content/en/background/platforms.md), [Scala EE beside Jakarta EE](content/en/background/jakarta-ee.md)

## The examples

Every Scala and sbt example on a page is code of a build in this repository, compiled and tested, so a page cannot show
code that no longer works. The builds are complete, to copy and to start from:

* [`examples/quickstart`](examples/quickstart): the quickstart's server, page and shared contract
* [`examples/guides`](examples/guides): a module for each guide
* [`examples/blog`](examples/blog): the tutorial's blog

## Working on the docs

[CONTRIBUTING.md](CONTRIBUTING.md) says how the pages are written and checked, and how the site is built, which is itself
an application of Scala EE UI.

## Licence

[MIT](LICENSE), as the family.
