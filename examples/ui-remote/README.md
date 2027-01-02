# Tasks on Scala EE Remote

A list of tasks in a database whose pages live on the server. The browser shows them and tells what its user does. There is
one project, for the JVM: no program of its own for the browser, no REST interface, no JSON.

## Run it

JDK 25 and sbt. The database is SQLite, a file that the server makes: there is nothing else to install.

```sh
sbt dev
```

Then open http://localhost:8080. When you save a file, sbt compiles it, starts the server again and reloads the page.

Things to try:

- Open the page in two windows. What one adds or ticks, the other shows. Open "Progress" in one: its chart follows too.
- Open a task in both and save it in both: the second is told that the task has changed.
- Type something, stop the server and start it again. The page comes back by itself, and what you typed is still there.
- Change a text in `TaskList.scala` while a form is half filled: the change is there, and so is what you typed.

## How it works

- `Server.scala`: the pages that are open (`RemoteUi`), the endpoint where a browser is connected to its page (`RemoteEndpoint`), and
  the servlets for the documents and for the style sheet, on a server that CDI starts.
- `Office.scala`: the document that every page is in, with its head and the router. The first answer is the same document.
- `Pages.scala`: the pages and their addresses. A link is a call, `routerLink(Pages(_.task(id)))`.
- `Tasks.scala`: what the pages can do with tasks, and who wants to hear of changes.
- `TaskList.scala`, `TaskEditor.scala`, `TaskTable.scala`, `Progress.scala`: the pages. The editor's form is bound to the task itself, in a session that
  lives as long as the page; the table reads the rows that are seen; the chart reads again when a task changes. Its style sheet,
  `public/files/chart.css`, is the one of Scala EE UI.
- `TasksSuite.scala`: the pages used as their user does, without a browser. `sbt testFull` runs it.

A handler runs on the server, so it may do what the server may:

```scala
on("submit", EventRule.prevent) { _ =>
  if fresh.validate() then later(tasks.add(fresh.value.get))
}
```

`later`, from `RemoteUi`, because a handler collects what it changes and must not wait meanwhile. What is inside runs right after it, and
may.

Check in a handler what the user may do: it is the server's interface now. This application has no login.

## Change the model

The tables follow the classes that extend `Root` when the server starts. A renamed member keeps its data, since `@SchemaId`
stays. A new member needs a value for the tasks that are there, and one that goes has to be named: both in `Data.scala`,
and the server says so before it changes anything. `data/` holds the database and the key of what browsers keep; delete it to
begin again.

`HOST`, `PORT` and `DATABASE` say where the server listens, by default 127.0.0.1 and 8080, and where the file is.
