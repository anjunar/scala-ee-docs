# What 2.0 brings

Scala EE 2.0.0 consolidates the additions introduced since 1.1 and adds an [idiomatic frontend](idiomatic.md). Use version 2.0.0 throughout the family, with the compatible 2.1.0 of UI and Remote, which adds [charts](../guides/ui/charts.md). Ember 4.0.0 builds on Scala EE UI 2.0.0.

## At a glance

| New | Library | Described in |
|---|---|---|
| Pages that live on the server, without a program of your own in the browser | Remote | [Scala EE Remote](../guides/ui/remote.md) |
| One transaction over the database, mail and a second database, finished after a crash | Transaction, a new library | [Transaction](../guides/transaction/index.md) |
| `sbt dev`: one command builds, starts, watches and reloads the page | Dev, a new sbt plug-in | [Build plug-ins](../reference/build.md#dev) |
| `sbt client/bundle`: the browser's program minified and compressed, with a limit for its size | Dev | [Build plug-ins](../reference/build.md#dev) |
| Pages rendered by a server on the JVM or in a native image | UI | [Rendering on the server](../guides/ui/rendering.md#on-the-jvm) |
| Pages as a trait, links as calls that the compiler checks | UI | [Router](../guides/ui/router.md#pages-as-a-contract) |
| The answers of a server render travel with the page | UI | [Calling the server](../guides/ui/server-calls.md#the-answers-travel-with-the-page) |
| Keys and prevented defaults declared where the handler is | UI | [Events and buttons](../guides/ui/events.md#keys-and-prevented-defaults) |
| The editor names its member by a selector | Ember 4.0 | [The editor in a form](../guides/ui/ember/form-field.md#name-the-member-by-a-selector) |
| Addresses that leave out the language | UI | [Router](../guides/ui/router.md#languages-in-the-address) |
| Compressed files sent as the build left them | Servlet | [Servlet](../guides/servlet/index.md#send-files-compressed) |
| Streams of events (server-sent events) in a REST contract | JAX-RS | [JAX-RS](../guides/jax-rs/index.md#streams-of-events) |
| A type without a JSON form is found in the build | JAX-RS | [JAX-RS](../guides/jax-rs/index.md#json-and-views) |
| Live queries: code that runs again when a commit changes what it read | ORM | [ORM](../guides/orm/index.md#live-queries) |
| PostgreSQL 15 to 19 in place of 19 alone; `ormValidate` runs by itself | ORM | [ORM](../guides/orm/index.md#the-build) |
| Live models: properties on the server that lead those in the browser | WebSocket | [WebSocket](../guides/websocket/index.md#live-models) |

## Which way to live data

Three of these keep a page up to date. They differ in where the page's code runs:

| The page | Use |
|---|---|
| runs in the browser and wants to hear of single events: a notice, the progress of a job | a [stream of events](../guides/jax-rs/index.md#streams-of-events) in the REST contract it calls anyway |
| runs in the browser and shows a model that others change | a [live model](../guides/websocket/index.md#live-models), fed by a [live query](../guides/orm/index.md#live-queries) |
| may live on the server | [Scala EE Remote](../guides/ui/remote.md): its handlers read the database themselves, and `RemoteUi.later` brings the news |

## Before you move to 2.0

* **`ormValidate` runs before the tests, `run` and `package`.** A build with a mapping that cannot work passed with 1.1 and
  fails now. `ormValidateOn := Set.empty` switches it off.
* **JAX-RS refuses to start with a type that the JSON mapper cannot map.** Until now the first call of that method was
  answered with 500.
* **`cdiValidate` no longer warns with `C301`** about the `@Path` of a REST contract.
* **A `@Dependent` bean that a component injected ends with the component**, and no longer with the page.
* A `match` over all cases of JAX-RS's `ResultKind` needs the new case `Events`.

## Try the release

Use the 2.0 libraries and plug-ins from Maven Central, with UI and Remote 2.1.0. The runnable code is in [examples/next](https://github.com/anjunar/scala-ee-docs/tree/master/examples/next).

<!-- pages: written by docsSync -->

---

[← The family](family.md) · [Contents](../SUMMARY.md) · [Scala EE 2.0 and the Idiomatic frontend →](idiomatic.md)
