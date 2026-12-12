# Scala EE

Jakarta EE's concepts for Scala 3: dependency injection, validation, REST, persistence and a user interface, as one
family of libraries. The same code runs on the JVM, as a GraalVM native image and on JavaScript engines.

## What it is

Scala EE takes the programming model a Jakarta EE developer knows, CDI's beans and scopes, Jakarta Validation's
constraints, Jakarta REST's resources, servlets, a persistence layer, and writes it for Scala 3: Scala types where Java
has its own, `Option` where Java has `null`, `Future` where Java has `CompletionStage`, and Scala annotations only.

One idea lies under all of it. A build plug-in, Scala EE Reflection, reads what the compiler knows about your classes
and generates their descriptions as ordinary Scala code. Nothing is found by reflection at run time, no class path is
scanned and no bytecode is generated. Three things follow:

- **One program, several platforms.** The JVM, a GraalVM native image without reachability metadata, Node.js, and the
  browser through Scala.js.
- **Errors at build time.** A bean nobody provides, two REST methods that answer the same requests, a constraint on a
  type it cannot check: the build reports them with a code and a source position, before the program starts.
- **One model on both sides.** A class with its properties, its constraints and its JSON form is compiled for the
  server and for the browser. A REST contract is a trait: the server implements it, the browser calls it.

## The family

[▶ The family as a live map](https://docs.anjunar.com/en#the-family "component: module-map")

Each member is a library with a release of its own, and an application takes the ones it needs.
[The family](start/family.md) says what each one is, what it stands in for and where it runs.

## Where to start

- [Quickstart](start/quickstart.md): from an empty directory to a REST endpoint with a page that calls it, in about
  fifteen minutes.
- [The family](start/family.md): the members one by one.
- [Tutorial](tutorial/index.md): a blog, built step by step, from the model to the pages.
- [Guides](guides/index.md): one member at a time, with recipes for common tasks.
- [Reference](reference/index.md): annotations, build settings, diagnostic codes and modules.
- [Background](background/index.md): why it is built this way, the platforms measured, and Scala EE beside Jakarta EE.

<!-- pages: written by docsSync -->

---

[Contents](SUMMARY.md) · [Quickstart →](start/quickstart.md)
