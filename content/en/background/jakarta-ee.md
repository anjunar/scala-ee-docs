# Scala EE beside Jakarta EE

For a developer who knows Jakarta EE: what is the same, what is written differently in Scala, and what was left out
on purpose. Each guide ends with the differences of its member in detail; this page gives the whole picture.

## What is the same

The concepts and most of the names. A bean is a bean, with scopes, qualifiers, producers, events, interceptors and
decorators; a servlet is a servlet; a resource has `@Path`, `@GET` and `@PathParam`; a constraint is `@NotBlank` or
`@Size`. An application has the same layers, and a Jakarta EE developer finds each piece where they expect it.

| Scala EE | In Jakarta EE's place | Usual implementation there |
|---|---|---|
| [Reflection](../guides/reflection/index.md) | `java.lang.reflect`, class path scanning, bytecode generation | Jandex, ByteBuddy |
| [Property](../guides/property/index.md) | JavaBeans properties | |
| [CDI](../guides/cdi/index.md) | Jakarta CDI 4.1 | Weld |
| [Validation](../guides/validation/index.md) | Jakarta Validation | Hibernate Validator |
| [JSON Mapper](../guides/json-mapper/index.md) | Jakarta JSON Binding and JSON Processing | Yasson, Jackson |
| [Servlet](../guides/servlet/index.md) | Jakarta Servlet 6.1 | Undertow |
| [JAX-RS](../guides/jax-rs/index.md) | Jakarta REST 4.0 | RESTEasy |
| [ORM](../guides/orm/index.md) | Jakarta Persistence | Hibernate |
| [Security](../guides/security/index.md) | Jakarta Security | Soteria |
| [Mail](../guides/mail/index.md) | Jakarta Mail | Angus Mail |
| [WebSocket](../guides/websocket/index.md) | Jakarta WebSocket | Undertow |
| [UI](../guides/ui/index.md) | Jakarta Faces, and the JavaScript framework beside the server | |

## What is written differently

* **Discovered in the build, not at start.** There is no scanning, no `beans.xml`, no `web.xml`. Beans, resources,
  endpoints and mappings come from Reflection's registry, which the build wrote; alternatives, interceptors and
  decorators are enabled by `@Priority`.
* **Checked in the build.** Unsatisfied dependencies, malformed constraints and wrong mappings fail `sbt test` with a
  stable code, before the application starts ([diagnostics](../reference/diagnostics.md)).
* **Scala's types.** `Option` where Jakarta returns `null`, `Future` where it has `CompletionStage`, immutable
  collections, enums, `FiniteDuration`. Annotations are Scala classes with Jakarta's names; `jakarta.*` annotations
  mean nothing to the family.
* **One model for every framework.** A model class holds its data in properties, which the form, the mapper,
  Validation and the ORM all read the same way.
* **Constructors inject.** A bean's primary constructor needs no `@Inject`; JAX-RS's `@Context` is for method
  parameters only, so classes take what they need through their constructor.
* **Values over mutable objects.** Headers, cookies, mails and settings are values; a header set after the response
  started is an error, not silently dropped.
* **Nothing blocks on Node.js.** Extension points that may wait answer a `Future`, and a server on Node.js waits in
  direct style through JSPI ([platforms](platforms.md)).
* **One REST contract.** The server's resource and the browser's client share a trait.
* **Aggregates, not a persistence context.** The ORM saves an aggregate with one statement on request, never at
  commit; there is no flush, no `merge`, no detached state, no lazy-loading proxy.
* **Stricter by default.** The HTTP parser refuses what RFC 9112 lets a server refuse; the JSON reader refuses
  duplicate keys; WebSocket messages are limited to 64 KiB; mail requires TLS before a password.

## What was left out on purpose

| Member | Left out |
|---|---|
| CDI | `@New`, `@Specializes`, passivation, the expression language, `@Interceptors`, `@ConversationScoped`, abstract decorators, build compatible extensions |
| Validation | method validation, class-level constraints, the expression language in messages, `payload`, `@ConvertGroup`, `@GroupSequenceProvider`, `@ScriptAssert` |
| Servlet | HTTP/2, AJP, session replication, `web.xml` and its declarative security |
| JAX-RS | `ContextResolver`, `RuntimeDelegate`, XML and JAXB, EJB, `@RolesAllowed`; sub-resource locators and server-sent events are not there yet |
| ORM | a second-level cache, JPQL, joined and table-per-class inheritance, databases other than PostgreSQL and SQLite |
| Security | built-in mechanisms (Basic, Form, OpenID Connect), database and LDAP stores, remember-me, `@RolesAllowed`, JASPIC |
| Mail | IMAP, POP3, folders and stores, S/MIME and DKIM signing |
| WebSocket | the client API, binary and partial messages, encoders and decoders, subprotocols and extensions |
| UI | a component tree on the server with every event posted back |

Some of it the family does in another place: a route policy is a JAX-RS filter, a role check is a line in a resource,
and the relay signs mail. The guides give the reasons member by member:
[CDI](../guides/cdi/index.md#what-differs-from-jakarta-ee),
[Validation](../guides/validation/index.md#what-differs-from-jakarta-ee),
[JSON Mapper](../guides/json-mapper/index.md#what-differs-from-jakarta-ee),
[Servlet](../guides/servlet/index.md#what-differs-from-jakarta-ee),
[JAX-RS](../guides/jax-rs/index.md#what-differs-from-jakarta-ee),
[ORM](../guides/orm/index.md#what-differs-from-jakarta-ee),
[Security](../guides/security/index.md#what-differs-from-jakarta-ee),
[Mail](../guides/mail/index.md#what-differs-from-jakarta-ee),
[WebSocket](../guides/websocket/index.md#what-differs-from-jakarta-ee) and
[UI](../guides/ui/index.md#what-differs-from-jakarta-ee).

<!-- pages: written by docsSync -->

---

[← The platforms](platforms.md) · [Contents](../SUMMARY.md)
