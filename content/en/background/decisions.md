# The decisions

Nine load-bearing architectural decisions shape every library in Scala EE. None was chosen for aesthetics alone: each
trades away a specific runtime cost or failure mode against measured alternatives, and carries explicit constraints you
should know up front.

## Reflection at build time

Jakarta EE discovers an application at startup: it scans the classpath, inspects classes through `java.lang.reflect`,
and synthesizes proxies with runtime bytecode libraries. That model breaks down in a GraalVM native image (requiring
fragile reachability metadata) and does not exist at all in Scala.js, where there are no JVM class files.

Scala EE shifts discovery into the build. **Scala EE Reflection** reads the compiler's TASTy trees and emits plain Scala
source describing each class: its properties, Scala types, typed annotation instances, and direct constructor/method
invokers. Every other library queries Reflection's compile-time registry instead of the JVM.

* **What it buys.** One program compiles cleanly for HotSpot, GraalVM `native-image` (zero reachability JSON), Node.js,
  and the browser. Scala's own type system survives intact: `Property` holders, default arguments, union types, and
  opaque types.
* **What it costs.** An extra compile pass and roughly 400 bytes of generated metadata per described member (385 bytes
  on a synthetic module, 408 bytes on a realistic one). Registry initialization adds ~10 ms to JVM startup. Setting
  `reflectionScope := ReflectionScope.Annotated` limits descriptors to framework-reachable classes.
* **What follows.** Anything the build did not describe does not exist at run time — you cannot dynamically drop a JAR
  into a plugin directory later. Members a framework reads must be public unless the class opts in with
  `derives PrivateAccess`; violations surface during compilation (`R117`).

## Proxies as generated source

CDI client proxies, interceptors, and decorators require classes that stand in front of target beans. Early versions of
Reflection relied on `java.lang.reflect.Proxy`, which is JVM-only. It was replaced by plain Scala proxy classes emitted
during compilation — one per registered shape: trait proxies, intercepted subclasses, and delegating wrappers.

* **Portable by construction.** Generated proxies run identically on the JVM, in native images (no proxy config JSON),
  and in Scala.js.
* **Measurably faster.** On the Graal JIT, generated trait proxies cut per-call overhead by 20–30% compared with JDK
  dynamic proxies. CDI client proxies and interceptors execute 2.2× to 4.1× faster per call than Weld's.
* **Closed proxy set.** Proxies exist only for shapes seen by the build. An injection point requiring an unproxyable
  class fails compilation (`C205`) rather than exploding on the first request.

## Properties as the model's fields

Domain models store state in observable `Property` holders rather than plain `var` fields and JavaBean accessors. A
property notifies listeners on change, tracks granular collection diffs, and exposes a single logical contract to every
framework in the stack.

* **One model, zero framework friction.** In Jakarta EE, JPA, JSON-B, and Bean Validation each inspect fields or getters
  under slightly different rules and ignore-annotations. In Scala EE, UI forms, Validation, JSON Mapper, and ORM all read
  the exact same logical properties through one resolver.
* **Shared across client and server.** The browser binds forms directly to the same model class the server validates,
  serializes, and persists.
* **Trade-off.** Each field carries a small holder object and listener slot. Because the ORM hooks lazy loading directly
  into the same property wrapper, no runtime entity subclassing or bytecode weaving is ever required.

## Checked in the build

Errors that Jakarta EE discovers only when booting an application server fail `sbt test` in Scala EE: unsatisfied or
ambiguous CDI beans (`cdiValidate`), mismatched validation constraints or missing message keys (`validationCheck`),
broken ORM mappings (`ormValidate`), and schema or query drift against a live database (`ormVerify`). Every failure
carries a stable diagnostic code ([Diagnostics](../reference/diagnostics.md)).

Because `cdiValidate` executes the exact same bootstrap sequence the server runs, a deployment that passes the build
starts with every bean, route, and provider verified.

## One REST contract for both sides

A service API is a single Scala trait in a cross-compiled `shared` module. The server's resource implements the trait;
the browser invokes it through JAX-RS's typed client. Methods accept and return domain types — including entities as
path parameters that the server resolves by identity — and return `Future` where execution must remain non-blocking on
Node.js and in the browser.

Rename a field, change a parameter type, or drop a route, and the Scala compiler flags both server and client in the
same compilation. There is no OpenAPI generation step and no second contract to drift out of sync.

## A closed world

Every class, bean, resource, WebSocket endpoint, and SQL mapping the application can execute is fixed at build time.
JSON Mapper instantiates only types declared by the model — never an arbitrary class named in an untrusted payload. CDI,
JAX-RS, and WebSocket read Reflection's static registry instead of scanning jars, and ORM prepares its SQL from the
verified mapping.

That closed-world discipline is both what makes zero-config GraalVM native images possible and what eliminates an entire
category of deserialization and reflection-gadget attacks by construction.

## Aggregates, one statement per operation

Scala EE ORM persists whole aggregates — a `Root` together with its owned entities, guarded by one root version. A save
diffs the aggregate against its loaded snapshot and executes a single SQL statement. References to other aggregates are
typed `Ref[R]` IDs that are never cascaded through. There is no persistence context to flush on commit and no detached
entity state.

Benchmarked against Hibernate 7.4 on the identical schema, saving an aggregate issued 3 statements where Hibernate
issued 8.5, achieving 0.91×–1.36× of Hibernate's median latency and a consistently lower p99 across every run. Reading a
page of 50 aggregates took 1.06×–1.18× of Hibernate's median; the ORM allocates slightly more per page because it
decodes aggregated row projections from JSON.

## Direct style on Node.js

On Node.js, database I/O returns JavaScript promises. Rather than bifurcating the entire ORM and service layer into
synchronous JVM APIs and monadic/callback Node.js twins, Scala EE compiles Node.js servers to **WebAssembly with JSPI**
(JavaScript Promise Integration). JSPI suspends the WebAssembly stack on a promise so request code runs in clean direct
style while Node.js's event loop serves concurrent requests.

The result: one `Session` API and one business-logic codebase for both JVM virtual threads and Node.js. Where a
framework extension point itself runs asynchronously across platforms, an explicit `Future`-returning twin is provided.

## Scala's types for Jakarta's

Scala EE keeps Jakarta's concepts and familiar names so experienced engineers orient immediately, while replacing Java
idioms with native Scala 3 types: `Option` for `null`, `Future` for `CompletionStage`, Scala `enum`s, immutable
collections, `FiniteDuration`, and Reflection's `Type` instead of `java.lang.reflect.Type`. All annotations are Scala
classes — `jakarta.*` Java annotations are ignored completely.

<!-- pages: written by docsSync -->

---

[← Background](index.md) · [Contents](../SUMMARY.md) · [The platforms →](platforms.md)
