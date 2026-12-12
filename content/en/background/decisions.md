# The decisions

A handful of decisions shape every member of the family. Each was taken against an alternative, on measurements;
this page gives them with their reasons and what they cost. The members' architecture documents hold the full
evidence.

## Reflection at build time

Jakarta EE finds an application's classes at run time: it scans the class path, reads annotations through
`java.lang.reflect`, and generates proxy classes with bytecode libraries. None of this exists in a GraalVM native image
without reachability metadata, nor in Scala.js, where there are no class files at all.

Scala EE moves it into the build. Reflection's generator reads the compiler's TASTy files and writes a description of
each class as Scala source: its members, their types in Scala's terms, its annotations with their values, and calls to
its constructors and methods. Every other member asks Reflection's registry instead of the JVM.

* **What it gives.** The same program runs on the JVM, in a native image, on Node.js and in the browser, without
  configuration. Scala's own view of a class is kept: properties, default arguments, union and opaque types.
* **What it costs.** A build step, and metadata of about 400 bytes per described member (385 on a synthetic module,
  408 on a realistic one). The registry adds about 10 ms to a JVM's start. `reflectionScope := Annotated` keeps the
  metadata to what the frameworks use.
* **What follows.** What the build did not describe does not exist at run time: a class cannot be loaded from a
  directory later. A member a framework needs must be public or its class must derive `PrivateAccess`; the build
  says so (R117).

## Proxies as generated source

Interceptors, client proxies of scoped beans and decorators need classes that stand in for others. Reflection first
used the JDK's dynamic proxies, which exist only on the JVM. They were replaced by proxies the generator writes as
Scala source: one per shape the build registers, a trait proxy, an intercepted subclass or a delegating class.

* They run on every platform, and a native image needs no reachability metadata for them.
* They are faster: trait proxies took 20 to 30 % less time per call than the JDK's on the Graal JIT. CDI's client
  proxies and interceptors cost 2.2 to 4.1 times less per call than Weld's.
* A proxy exists only for a shape the build saw. An injection point the build cannot serve with a proxy is a build
  error (C205), not a failure at run time.

## Properties as the model's fields

A model class holds its data in `Property` values, not in plain fields with accessors. A property is observable: a
form follows it, the JSON mapper reads and writes it, Validation checks it, and the ORM knows what changed and loads a
collection when it is first touched.

* One model serves every framework. Jakarta EE's specifications each read fields or accessors in their own way, with
  their own annotations for what to skip; here they read the same properties through one resolution.
* The browser and the server share the classes: the form edits the object the mapper sends and the server validates.
* The cost is a wrapper per field and its listeners; the ORM's lazy loading uses the same hook, so no class is
  subclassed at run time to intercept a field.

## Checked in the build

What Jakarta EE reports when the application starts, the family reports when it is built: CDI's unsatisfied and
ambiguous dependencies (`cdiValidate`), Validation's malformed constraints and missing messages (`validationCheck`),
the ORM's mappings (`ormValidate`), and with a database the ORM's statements and schema (`ormVerify`). Each problem has
a stable code ([diagnostics](../reference/diagnostics.md)). CDI's check runs the same bootstrap the application runs, so
a deployment that passes it finds every bean it needs when it starts.

## One REST contract for both sides

A REST API is a Scala trait in a module the server and the browser share. The server's resource implements it; the
browser calls it through JAX-RS's client. Its methods take the entities themselves, also as path parameters, which the
server loads by their identity, and answer `Future`s, because on Node.js and in the browser nothing may block.

The compiler then checks every change on both sides at once; with a contract per side, the two copies could drift
apart where no compiler sees it.

## A closed world

Everything the program may do is known when it is built. The JSON mapper creates only classes the model declares,
never one named by a document; CDI's beans, JAX-RS's resources and WebSocket's endpoints come from the registry, not
from a scan; the ORM's statements are prepared from the mapping. This is what a native image requires, and it closes
a class of attacks: a document cannot name a class to instantiate.

## Aggregates, one statement per operation

The ORM loads and saves aggregates: a root with what it owns, under one version. A save is one SQL statement for the
whole aggregate, with the root's version as its guard; references to other roots are ids, never written through.
There is no persistence context to flush and no detached state.

Against Hibernate 7.4 on the same schema, a save sent 3 statements where Hibernate sent 8.5, with a median between 0.91
and 1.36 of Hibernate's and a lower 99th percentile in every run; a page of 50 aggregates took 1.06 to 1.18 of
Hibernate's median. The ORM allocates more per page, for the JSON it reads rows as.

## Direct style on Node.js

On Node.js, waiting for PostgreSQL means waiting for a promise. Rather than give every API an asynchronous twin, the
server is linked to WebAssembly with JSPI, which lets code wait for a promise as if the call blocked, while the event
loop serves other requests. So the ORM has one `Session`, the same on the JVM and on Node.js, and a request's code
reads the same on both. Where a framework's extension point may wait, it has a counterpart that answers a `Future`.

## Scala's types for Jakarta's

The APIs keep Jakarta's names and concepts, so a Jakarta EE developer finds their way, but use Scala's types: `Option`
where Jakarta returns `null`, `Future` for `CompletionStage`, Scala enums, immutable collections, Reflection's `Type`
for `java.lang.reflect.Type`. Annotations are Scala annotation classes with Jakarta's names; `jakarta.*` annotations
mean nothing to the family.

<!-- pages: written by docsSync -->

---

[← Background](index.md) · [Contents](../SUMMARY.md) · [The platforms →](platforms.md)
