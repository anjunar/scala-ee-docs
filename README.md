# Scala EE Docs

The documentation of the Scala EE family: one site for all members, written in Markdown, shown by a site that is
itself built with Scala EE UI. Every Scala and sbt example on a page is code of a build under `examples/`, compiled and
tested, so a page cannot show code that no longer works.

The site's address is [docs.anjunar.com](https://docs.anjunar.com/en), where the Anjunar stack's docs tenant mounts
the pages through the library `scala-ee-docs-site`. A page's address there is its locale and its file's path:
`content/en/guides/orm/index.md` is `https://docs.anjunar.com/en/guides/orm`. The README of every member links to
these addresses, so a page that moves needs its links there changed too.

The pages follow [Diátaxis](https://diataxis.fr/): a quickstart and a tutorial to learn from (`start/`, `tutorial/`),
a guide per member for the work at hand (`guides/`), tables to look things up in (`reference/`), and the reasons
(`background/`).

```text
content/<locale>/   the pages; SUMMARY.md names them in their order
examples/           the builds whose code the pages show (complete sbt builds a reader can copy)
site/               scala-ee-docs-site: the pages as a Scala EE UI library (catalogue, Markdown view, navigation, routes)
app/                the site on its own: a document around the library, rendered on Node.js, hydrated in the browser
tools/              the development server, the static export and the browser check (Node.js)
project/            DocsContent.scala: how the build reads content/ and examples/
```

## Working on the site

sbt 2.1.2, JDK 25 and Node.js 26; the family's 1.1 snapshots and scalajs-ember 2.0 from the local Ivy repository.

```text
sbt docsCheck        # the pages: snippets as the examples have them, links, SUMMARY.md
sbt docsSync         # writes the examples' code into the pages' snippet blocks
sbt examplesCheck    # compiles and tests every build under examples/ (the commands of its check.sbt-commands)
sbt assets           # links the site to target/site (assetsRelease: with the optimizer)
npm run serve        # http://localhost:8140/ ; a reload shows a new "sbt assets"
npm run check        # Chromium: every page hydrates, the navigation, the module map, copy, the narrow layout
npm run export       # target/static: every page as a file, for a host without Node.js (DOCS_BASE=/path)
sbt site/publishLocal  # the library for an application that mounts the pages (the stack's docs tenant)
```

`npm run check` takes Playwright from `SCALA_EE_PLAYWRIGHT_HOME` or `../scala-ee-ui`.

## Writing a page

1. Write `content/en/<section>/<name>.md` and list it in `content/en/SUMMARY.md` under its section. A page's address is
   its file's: `start/quickstart.md` is `/start/quickstart`, an `index.md` is its directory.
2. A page starts with `# Title` and one paragraph below it, its summary (the lead on the page and the description in
   the document's head). Sections are `##` and `###`; they are the page's table of contents and its anchors.
3. Link other pages as files, `[the family](../start/family.md#releases)`; the build checks the file and the anchor,
   and the site turns the link into a route.
4. Notes are GitHub's alerts: `> [!NOTE]`, `> [!TIP]`, `> [!IMPORTANT]`, `> [!WARNING]`. Tables are GitHub's.
5. A live component is placed by name, in a block ```` ```component ````: `module-map`, or one of the live examples
   (below). `DocComponents` knows the names.

The pages are plain Markdown, so they read on GitHub as they are.

## Showing code

A `scala` or `sbt` block shows code of `examples/` and names it in its info string. The build refuses one that does not.

````markdown
```scala src=quickstart/shared/src/main/scala/quickstart/Task.scala#task
```
````

* `src=<path>#<label>` is the text between the two lines `// #<label>` of `examples/<path>` (also `# #label` and
  `<!-- #label -->`); without a label, the whole file. Marker lines never show.
* `sbt docsSync` writes the code into the block, so the page reads the same on GitHub; `sbt docsCheck` fails when a
  block differs from its file. The site always shows the file as it is.
* Other blocks (`sh`, `json`, `text`, `html`) are free; `title=build.properties` gives one a label.

A block whose info string ends with `fold title=Imports` is shown closed, with that title.

An example is a complete sbt build under `examples/<name>/` with a `check.sbt-commands` file, the commands
`examplesCheck` runs in it. A guide's examples can share one build with a module per topic.

## Live examples

The pages of the UI part run their examples. Such an example is a component under `examples/guides/ui/.../demo/` or
`examples/guides/ember/.../demo/`, compiled with the guides and once more into the site's library, so the code on a page
is the code that runs on it. A new one is a class there with labelled parts, a line in `Demos` or `EmberDemos`, and a
block with its name on the page. `DemoSuite` renders each on the server; `npm run check` hydrates them in Chromium.

The controls bring class names and no styles: an application that mounts the pages loads `@anjunar/scalajs-ui`'s
stylesheets and the Material icon font (`@fontsource/material-icons`), as `app/` does.

## Another language

`content/de/` holds the German pages under the same paths, with its own `SUMMARY.md`. A page that is not translated yet
is shown in English; the navigation is the language's own once its `SUMMARY.md` lists every page.

## Mounting the pages in an application

```scala
val docs   = DocsMount()                                   // or DocsMount("/docs")
val router = new Router(DocsSite.routes(docs) ++ ownRoutes, url, config)
child(DocsNavigation.of(docs, router, locale)) {}          // the sidebar
```

The live examples show a picture, `scala-ee-docs/harbour.svg` in the library's resources. `DocsMount(assets = "/docs")` names the
path the application serves it under; `/assets` unless given.

The styles are `scala-ee-docs/docs.css` in the library's resources; they read the application's design roles
(`--color-canvas`, `--color-interactive`, `--font-code` and the others its header lists), with fallbacks.
`DocsMessages.entries` are the German texts of the library's own controls for the application's catalogue.

## Licence

MIT, as the family.
