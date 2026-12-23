# Scala EE beside Jakarta EE

A concise architectural translation for Jakarta EE engineers: what transfers directly, what changes in Scala 3, and
which legacy specification features were deliberately left out. Each library guide documents its own detailed deltas;
this page summarizes the entire stack.

## What is the same

The layered architecture and vocabulary. A bean still has scopes, qualifiers, producers, events, interceptors, and
decorators; a servlet is still a servlet; a REST endpoint still uses `@Path`, `@GET`, and `@PathParam`; constraints are
still `@NotBlank` and `@Size`. An engineer experienced with WildFly or Quarkus will recognize every layer on sight.

| Scala EE | Jakarta EE specification | Common Java implementation |
|---|---|---|
| **[Reflection](../guides/reflection/index.md)** | `java.lang.reflect`, classpath scanning, bytecode proxies | Jandex, Byte Buddy |
| **[Property](../guides/property/index.md)** | JavaBeans properties | — |
| **[CDI](../guides/cdi/index.md)** | Jakarta CDI 4.1 | Weld |
| **[Validation](../guides/validation/index.md)** | Jakarta Validation | Hibernate Validator |
| **[JSON Mapper](../guides/json-mapper/index.md)** | Jakarta JSON Binding & JSON Processing | Yasson, Jackson |
| **[Servlet](../guides/servlet/index.md)** | Jakarta Servlet 6.1 | Undertow |
| **[JAX-RS](../guides/jax-rs/index.md)** | Jakarta REST 4.0 | RESTEasy |
| **[ORM](../guides/orm/index.md)** | Jakarta Persistence | Hibernate |
| **[Security](../guides/security/index.md)** | Jakarta Security | Soteria |
| **[Mail](../guides/mail/index.md)** | Jakarta Mail | Angus Mail |
| **[Transaction](../guides/transaction/index.md)** | Jakarta Transactions | Narayana |
| **[WebSocket](../guides/websocket/index.md)** | Jakarta WebSocket | Undertow |
| **[UI](../guides/ui/index.md)** | Jakarta Faces (plus separate JS front-ends) | — |

## What is written differently

* **Build-time discovery, no XML descriptors.** There is no classpath scanning, no `beans.xml`, and no `web.xml`. Beans,
  resources, endpoints, and ORM mappings come from Reflection's generated registry; alternatives, interceptors, and
  decorators activate via `@Priority`.
* **Validated before the server starts.** Unsatisfied dependencies, invalid constraints, and broken mappings fail
  `sbt test` with stable diagnostic codes ([Diagnostics](../reference/diagnostics.md)).
* **Idiomatic Scala 3 types.** `Option` replaces `null`, `Future` replaces `CompletionStage`, immutable collections and
  Scala `enum`s replace Java utilities, and `FiniteDuration` replaces raw timeout longs. All annotations are Scala
  classes — `jakarta.*` annotations are ignored.
* **One unified property model.** Domain objects store state in `Property` holders that UI forms, Validation, JSON
  Mapper, and ORM all inspect through one resolution engine.
* **Constructor injection by default.** A bean's primary constructor injects automatically without `@Inject`. In JAX-RS,
  `@Context` applies to method parameters only; resource classes and providers take dependencies through constructors.
* **Immutable values, loud failures.** HTTP headers, cookies, mail messages, and configuration objects are values.
  Mutating a response header after commit throws immediately instead of being silently ignored.
* **Non-blocking portability to Node.js.** Async extension points return `Future`, while Node.js servers execute
  database calls in direct style via WebAssembly JSPI ([The platforms](platforms.md)).
* **One shared REST contract.** Server resources implement the exact trait the browser client invokes.
* **Explicit aggregates instead of a persistence context.** The ORM persists aggregates on explicit `save` in one SQL
  statement — never implicitly at commit. There is no flush, no `merge`, no detached entity state, and no lazy proxy.
* **Strict wire defaults.** The HTTP parser rejects everything RFC 9112 permits rejecting; the JSON parser rejects
  duplicate keys; WebSocket frames default to a 64 KiB cap; SMTP refuses to send passwords without TLS.

## What was left out on purpose

| Member | Intentionally omitted |
|---|---|
| **CDI** | `@New`, `@Specializes`, passivation, Expression Language, `@Interceptors`, `@ConversationScoped`, abstract decorators, build-compatible extensions |
| **Validation** | Method validation, class-level constraints, Expression Language in messages, `payload`, `@ConvertGroup`, `@GroupSequenceProvider`, `@ScriptAssert` |
| **Servlet** | HTTP/2, AJP, session replication, `web.xml`, declarative security constraints |
| **JAX-RS** | `ContextResolver`, `RuntimeDelegate`, XML / JAXB, EJB, `@RolesAllowed` (sub-resource locators are not implemented yet; server-sent events come with [1.2](../start/next.md)) |
| **ORM** | Second-level cache, JPQL, joined and table-per-class inheritance (single-table inheritance is supported), databases beyond PostgreSQL and SQLite |
| **Security** | Built-in auth mechanisms (Basic, Form, OIDC), database/LDAP stores, remember-me, `@RolesAllowed`, JASPIC |
| **Mail** | IMAP, POP3, folders/stores, S/MIME, and DKIM signing |
| **Transaction** | XA drivers, `UserTransaction` and transactions bound to a thread, nested transactions, transactions across services, a log in files |
| **WebSocket** | Client API, binary/partial frames, encoders/decoders, subprotocols, extensions |
| **UI** | Server-resident component trees posting every UI event back over HTTP. [Scala EE Remote](../guides/ui/remote.md) is a server-resident tree over a WebSocket, as a choice |

In most cases, the omitted mechanism lives somewhere cleaner: route authorization is a JAX-RS filter, field visibility
is the Property Policy, and DKIM signing belongs on the mail relay. For member-by-member details, see:
[CDI](../guides/cdi/index.md#what-differs-from-jakarta-ee),
[Validation](../guides/validation/index.md#what-differs-from-jakarta-ee),
[JSON Mapper](../guides/json-mapper/index.md#what-differs-from-jakarta-ee),
[Servlet](../guides/servlet/index.md#what-differs-from-jakarta-ee),
[JAX-RS](../guides/jax-rs/index.md#what-differs-from-jakarta-ee),
[ORM](../guides/orm/index.md#what-differs-from-jakarta-ee),
[Security](../guides/security/index.md#what-differs-from-jakarta-ee),
[Mail](../guides/mail/index.md#what-differs-from-jakarta-ee),
[Transaction](../guides/transaction/index.md#what-differs-from-jakarta-ee),
[WebSocket](../guides/websocket/index.md#what-differs-from-jakarta-ee), and
[UI](../guides/ui/index.md#what-differs-from-jakarta-ee).

<!-- pages: written by docsSync -->

---

[← The platforms](platforms.md) · [Contents](../SUMMARY.md)
