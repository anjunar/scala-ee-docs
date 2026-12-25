# What 1.2 brings

Scala EE 1.2 arrives library by library. **UI**, by now at **1.4.0**, **Transaction 1.2.0** and **Dev 1.2.0** are on Maven Central and work with
the other libraries at 1.1. The editor for them, **Ember 3.8.0**, is there too. ORM, JAX-RS, WebSocket, Servlet and CDI have theirs on
the `master` branch, not on Maven Central.
This page lists what is new, says which page describes it, and how to try now what is not released. Everything else in this documentation is 1.1.

A section about something that is not released begins with this note:

> [!IMPORTANT]
> New in 1.2, which is not released yet.

## At a glance

| New | Library | Described in |
|---|---|---|
| **On Maven Central** | | |
| Pages that live on the server, without a program of your own in the browser | Remote 0.10, a new library on UI 1.4 | [Scala EE Remote](../guides/ui/remote.md) |
| One transaction over the database, mail and a second database, finished after a crash | Transaction, a new library | [Transaction](../guides/transaction/index.md) |
| `sbt dev`: one command builds, starts, watches and reloads the page | Dev, a new sbt plug-in | [Build plug-ins](../reference/build.md#dev) |
| `sbt client/bundle`: the browser's program minified and compressed, with a limit for its size | Dev | [Build plug-ins](../reference/build.md#dev) |
| Pages rendered by a server on the JVM or in a native image | UI | [Rendering on the server](../guides/ui/rendering.md#on-the-jvm) |
| Pages as a trait, links as calls that the compiler checks | UI | [Router](../guides/ui/router.md#pages-as-a-contract) |
| The answers of a server render travel with the page | UI | [Calling the server](../guides/ui/server-calls.md#the-answers-travel-with-the-page) |
| Keys and prevented defaults declared where the handler is | UI | [Events and buttons](../guides/ui/events.md#keys-and-prevented-defaults) |
| The editor names its member by a selector | Ember 3.8 | [The editor in a form](../guides/ui/ember/form-field.md#name-the-member-by-a-selector) |
| Addresses that leave out the language | UI 1.4 | [Router](../guides/ui/router.md#languages-in-the-address) |
| **Not released yet** | | |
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

## Before you move to 1.2

* **`ormValidate` runs before the tests, `run` and `package`.** A build with a mapping that cannot work passed with 1.1 and
  fails now. `ormValidateOn := Set.empty` switches it off.
* **JAX-RS refuses to start with a type that the JSON mapper cannot map.** Until now the first call of that method was
  answered with 500.
* **`cdiValidate` no longer warns with `C301`** about the `@Path` of a REST contract.
* **A `@Dependent` bean that a component injected ends with the component**, and no longer with the page.
* A `match` over all cases of JAX-RS's `ResultKind` needs the new case `Events`.

## Try it before the release

Each library's `master` builds against the released versions of the others, so clone the ones you want in any order and put
their snapshots into the local Ivy repository:

```sh
git clone https://github.com/anjunar/scala-ee-websocket
cd scala-ee-websocket
sbt --server publishAllLocal
```

In `scala-ee-orm` the command is `sbt --server "publishLocal; sbtScalaEeOrm/publishLocal"`.

The version is `1.2.0-SNAPSHOT`. Name every library you want in that version in `libraryDependencies`, also one that another
brings along: the others ask for its 1.1.0.

The code on these pages is compiled and tested against such snapshots:
[`examples/next`](https://github.com/anjunar/scala-ee-docs/tree/master/examples/next).

<!-- pages: written by docsSync -->

---

[← The family](family.md) · [Contents](../SUMMARY.md) · [A blog, step by step →](../tutorial/index.md)
