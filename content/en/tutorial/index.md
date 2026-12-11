# A blog, step by step

The tutorial builds a complete application on the family: a blog with posts in two languages, editors who sign in, an
editor for Markdown, and pages rendered on the server. It is being written; this page says what it will cover.

## The application

The blog is a real project, pure Scala from the database to the browser. One code base gives three servers: on
Node.js, linked to WebAssembly; on the JVM; and as a GraalVM native image. The browser's program and the server share
the model and the REST contracts.

## The chapters

1. **The model.** Posts, tags, accounts and media as classes with properties; constraints; what is a root and what
   belongs to one.
2. **The database.** The ORM's session, queries in its DSL, the schema manager that creates and changes the tables.
3. **The REST contracts.** One trait per resource, implemented by the server; paged lists, search parameters, an
   entity as a path parameter.
4. **JSON.** The mapper's views, references to other objects, versions and the answer to a stale save.
5. **Accounts.** Sign-in with Scala EE Security, sessions, registration by mail with Scala EE Mail.
6. **Who may do what.** The Property Policy: a member only editors read, a post only its author changes.
7. **The pages.** Components, the router, forms over the model, translations.
8. **Rendering on the server.** The same pages rendered to HTML and hydrated in the browser.
9. **Three platforms.** Node.js, the JVM and a native image from one code base, and what was measured on each.

Until the chapters are here, the [quickstart](../start/quickstart.md) shows the same structure in its smallest form.
