# A blog, step by step

The tutorial walks through a complete application on the family: a blog with posts in two languages, editors who sign
in, an editor for Markdown, and pages rendered on the server.

## The application

The blog is a real project, pure Scala from the database to the browser. One code base gives three servers: on
Node.js, linked to WebAssembly; on the JVM; and as a GraalVM native image. The browser's program and the server share
the model and the REST contracts.

Its code is the build `examples/blog` of this documentation, and every piece of code in the chapters is cut from it:
the build compiles, its CDI deployment is validated and the browser's program is linked whenever the documentation is
checked.

| Module | Platforms | What it holds |
|---|---|---|
| `model` | JVM, Scala.js | the roots, the wire classes, the REST contracts |
| `backend` | JVM (and native image), Node.js | CDI beans, resources, security, mail, the page renderer |
| `frontend` | browser, Node.js | the pages, the router, the forms, the translations |

## The chapters

1. **[The model](model.md).** Posts, tags, accounts and media as classes with properties; constraints; references
   between roots.
2. **[The database](database.md).** The database as a bean, the schema manager that creates and changes the tables, a
   session per request, queries in the ORM's DSL.
3. **[The REST contracts](rest.md).** One trait per resource, implemented by the server and called by the browser;
   search parameters, an entity as a path parameter.
4. **[JSON](json.md).** The mapper's rules, members a request may not set, references, versions and the answer to a
   stale save.
5. **[Accounts](accounts.md).** Sign-in with Scala EE Security, sessions, registration and a new password by mail with
   Scala EE Mail.
6. **[Who may do what](permissions.md).** Roles, links that say what is allowed, CSRF, and when the Property Policy is
   the better tool.
7. **[The pages](pages.md).** Components, the router, forms over the model, the Markdown editor, translations.
8. **[Rendering on the server](server-rendering.md).** The same pages rendered to HTML and taken over in the browser.
9. **[Three platforms](platforms.md).** Node.js, the JVM and a native image from one code base, and what was measured
   on each.

The [quickstart](../start/quickstart.md) shows the same structure in its smallest form; the
[guides](../guides/index.md) go deeper into each member.

<!-- pages: written by docsSync -->

---

[← The family](../start/family.md) · [Contents](../SUMMARY.md) · [1. The model →](model.md)
