# Tasks on Scala EE UI Remote

A list of tasks in a database whose pages live on the server. The browser shows them and tells what its user does. There is
one project, for the JVM: no program of its own for the browser, no REST interface, no JSON.

## Run it

JDK 25 and sbt. The database is SQLite, a file that the server makes: there is nothing else to install.

```sh
sbt dev
```

Then open http://localhost:8080. When you save a file, sbt compiles it, starts the server again and reloads the page.

Things to try:

- Open the page in two windows. What one adds, ticks or deletes, the other shows.
- Open a task in both and save it in both: the second is told that the task has changed.
- With `sbt run` in place of `sbt dev`: type something, stop the server and start it again. The page comes back by itself,
  and what you typed is still there.
- Turn JavaScript off, or look at the page's source: the tasks are there, since the first answer is an ordinary page.

## How it works

- `Site.scala`: the first answer of a page, the ready-made program of 7 KB that shows it, and the endpoint `/ui` where a
  browser is connected to its page.
- `Pages.scala`: the pages and their addresses. A link is a call, `routerLink(Pages(_.task(id)))`.
- `TaskList.scala`: `database.live` runs again after each commit that changed a task and brings the news to this page.
- `TaskEditor.scala`: the form is bound to the task itself, in a session that lives as long as the page.

A handler runs on the server, so it may do what the server may:

```scala
on("submit") { _ =>
  if fresh.validate() then
    later:
      database.session(Session.current.save(fresh.value.get))
}
```

`later` because a handler collects what it changes and must not wait meanwhile. What is inside runs right after it, and may.

Check in a handler what the user may do: it is the server's interface now.

## Change the model

The tables follow the classes that extend `Root` when the server starts. A renamed member keeps its data, since `@SchemaId`
stays. A new member needs a value for the tasks that are there, and one that goes has to be named: both in `Data.scala`,
and the server says so before it changes anything. `tasks.db` holds the data; delete it with `tasks.db-shm` and
`tasks.db-wal` to begin again.

`HOST`, `PORT` and `DATABASE` say where the server listens, by default 127.0.0.1 and 8080, and where the file is.
