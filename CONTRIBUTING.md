# Working on the docs

The documentation is written in Markdown, in English, and read in two places: here on GitHub and on
[docs.anjunar.com](https://docs.anjunar.com/en), where an application mounts the pages through the library
`scala-ee-docs-site`. A page's address there is its file's path: `content/en/guides/orm/index.md` is
`https://docs.anjunar.com/en/guides/orm`. The README of every member links to these addresses, so a page that moves
needs its links there changed too.

The pages follow [Diátaxis](https://diataxis.fr/): a quickstart and a tutorial to learn from (`start/`, `tutorial/`),
a guide per member for the work at hand (`guides/`), tables to look things up in (`reference/`), and the reasons
(`background/`).

```text
content/en/         the pages; SUMMARY.md names them in their order
examples/           the builds whose code the pages show (complete sbt builds a reader can copy)
site/               scala-ee-docs-site: the pages as a Scala EE UI library for Scala.js and the JVM (catalogue, Markdown view,
                    navigation, routes)
islands/            the library's programs for the browser: the live examples, the pieces of the home page
app/                the site on its own, a document around the library: rendered on Node.js and hydrated in the browser, or
                    on a server of the JVM, whose pages live there with Scala EE Remote
tools/              the development server, the static export and the checks of a running site (Node.js)
project/            DocsContent.scala: how the build reads content/ and examples/
```

A mistake on a page is best reported as an [issue](https://github.com/anjunar/scala-ee-docs/issues) with the page's
name, or mended in a pull request. Plain, precise sentences, no marketing, and a claim only where it was checked.

## Working on the site

sbt 2.1.2, JDK 25 and Node.js 26; the family's releases, UI 1.4 and Ember 3.8 come from Maven Central.

```text
sbt docsCheck        # the pages: snippets as the examples have them, links, SUMMARY.md
sbt docsSync         # writes the examples' code into the pages, and the links below each page
sbt examplesCheck    # compiles and tests every build under examples/ (the commands of its check.sbt-commands)
sbt site/test        # the navigation's tree, and the search: its texts, its anchors, its order (siteJVM/test: on the JVM)
sbt appJVM/test      # the site on a server of the JVM: every page by many threads, and all that a reader can do with one
sbt assets           # links the site to target/site (assetsRelease: with the optimizer)
npm run serve        # http://localhost:8140/ ; a reload shows a new "sbt assets"
sbt "appJVM/run 8141" # http://localhost:8141/ : the same site on the JVM, with the files of "sbt assets"
npm run same         # both servers send the same documents, character by character
npm run check        # Chromium: every page comes alive, its elements are filled, tabs, navigation, search, headings, copying,
                     # the live examples, the home page, the narrow layout; npm run check http://localhost:8141 on the JVM
npm run export       # target/static: every page as a file, for a host without Node.js (DOCS_BASE=/path)
sbt site/publishLocal siteJVM/publishLocal    # the library for an application that mounts the pages (the stack's docs site)
sbt site/publishSigned siteJVM/publishSigned  # a release of it, staged and signed for scripts/publish-central.ps1 (owner only)
```

`npm run check` takes Playwright from `SCALA_EE_PLAYWRIGHT_HOME` or `../scala-ee-ui`; `READERS` (6) says how many windows it
uses at once, `TIMES=1` how long each part takes.

### Pages that run anywhere

The library's pages are one source for two rows, `scala-ee-docs-site_sjs1_3` and `scala-ee-docs-site_3`, and their markup is
the same in both. A page may live on a server, many of them at once, so in `site/src/main` and `site/src/shared`

* nothing names the browser: the build refuses `org.scalajs`, `scala.scalajs` and `UiEvent.raw`. What a listener wants of an
  event it says beforehand, as an `EventRule`;
* an `object` keeps nothing that changes, but for what is computed once and safe for many threads;
* no handler follows a pointer, a scrollbar or a clock;
* nothing depends on the machine's language: `DocsSearchIndex.lower` in place of `toLowerCase`, since Scala.js has no `Locale`.

What only a browser can do is an island's: an element that the page places empty and describes with attributes, and that a
program of the browser fills. `site/src/main/resources/scala-ee-docs/docs.js` has the small ones that every page needs
(copying, the heading the reader is at, the focus of a dialog, the search's keys). The programs of `islands/` have the live
examples (`ui`, `ember`) and the pieces of the home page (`home`); the build links them into the library's JARs, and a page
loads those it has a use for. Islands are at work in a document whose page is not alive, too.

## Writing a page

1. Write `content/en/<section>/<name>.md` and list it in `content/en/SUMMARY.md`, where the reader should find it (the
   next section). A page's address is its file's: `start/quickstart.md` is `/start/quickstart`, an `index.md` is its
   directory.
2. A page starts with `# Title` and one paragraph below it, its summary (the lead on the page and the description in
   the document's head). Sections are `##` and `###`; they are the page's table of contents and its anchors, which are
   the ones GitHub makes.
3. Link other pages as files, `[the family](../start/family.md#releases)`; the build checks the file and the anchor,
   and the site turns the link into a route.
4. Notes are GitHub's alerts: `> [!NOTE]`, `> [!TIP]`, `> [!IMPORTANT]`, `> [!WARNING]`. Tables are GitHub's.
5. The last lines of a page, from `<!-- pages: … -->` on, are written by `sbt docsSync`: the links to the page before, the
   contents and the page after. The site leaves them out, it has its own.

## Where a page stands: `SUMMARY.md`

`SUMMARY.md` is the navigation, a tree:

```text
## Guides                                   an area: a tab of the site
- [Overview](guides/index.md)               a page
- Server and data                           a label without a link: a group, which folds
  - [ORM](guides/orm/index.md)              a page with pages below it is a guide
    - Queries                               a group inside the guide
      - [Joins](guides/orm/joins.md)        a page of the guide
```

The navigation beside a page shows one thing at a time: inside a guide that guide's pages, elsewhere the area's entries,
on the start page everything. So a member's guide grows without making the list of the others longer: give its first page
pages below it, in groups once there are more than a handful, and it becomes a guide with a list of its own. The way to a
page above its title, the pages before and after it and the search's answers follow the same tree.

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

A block that is shown closed, such as the imports of a page's examples, stands in a fold, with the empty lines:

````markdown
<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Forms.scala#imports
```

</details>
````

An example is a complete sbt build under `examples/<name>/` with a `check.sbt-commands` file, the commands
`examplesCheck` runs in it. A guide's examples can share one build with a module per topic.

### What is not released yet

The pages describe the released versions. A section about a feature that waits for a release begins with the note that
[What 1.2 brings](content/en/start/next.md) shows, and its code comes from `examples/next`. That build
needs snapshots of members in the local Ivy repository, and `examplesCheck` leaves out a build with a file `unreleased`;
`sbt --server -Ddocs.unreleased=true examplesCheck` includes it.

With the last release: delete the file `unreleased`, name the released versions in the build, remove the notes
(`grep -rn "not released yet" content`), look through `reference/` and `start/family.md`, and take `start/next.md` out.

## Live examples

The pages of the UI part run their examples on the site. On GitHub such an example is a link there; the link's title
names the component:

```markdown
[▶ Live example](https://docs.anjunar.com/en/guides/ui/forms#a-model-and-its-form "component: ui/profile")
```

The link leads to the section it stands in, which `docsCheck` checks. A live example is a component under
`examples/guides/ui/.../demo/` or `examples/guides/ember/.../demo/`, compiled with the guides and once more into a program
of the site's library (`islands/`), so the code on a page is the code that runs on it. A new one is a class there with
labelled parts, a line in `Demos` or `EmberDemos`, and a link with its name on the page. `DemoSuite` renders each on the
server; `npm run check` looks at them in Chromium. An example is on its own on the page: it gets no content and no routes
from it.

The controls bring class names and no styles: an application that mounts the pages loads stylesheets for them
(`app/web/ui` here) and the Material icon font (`@fontsource/material-icons`), as `app/` does.

## Where the facts come from

Every statement was checked against the member's code or its own documents, and the measurements are the ones those
documents record: the annotations' parameters and defaults as declared, the build keys from the plug-ins' `autoImport`
and `projectSettings`, the diagnostic codes from the members' architecture documents and sources, the platforms' numbers
from the [blog project](https://github.com/anjunar/scala-ee-blog-projekt). When a member changes, these pages change with
it; the tables of the reference are the ones most likely to drift. `examples/blog` is a copy of the blog project with the
lines that mark the excerpts: after a change there, copy it again and keep the markers.

## Mounting the pages in an application

```scala
val docs   = DocsMount()                                   // or DocsMount("/docs")
val router = new Router(DocsSite.routes(docs) ++ ownRoutes, url, config)
val path   = DocsPath.of(router, url, config, locale.get)  // the page shown, known before the router is mounted
val search = new DocsSearch(docs, locale)
val menu   = Property(false)                               // the drawer of a narrow screen; the header's button sets it

header {
  child(search.button) {}
  docsSections(docs, path, locale)                         // the areas, as tabs
}
docsSidebar(docs, path, locale, menu) {                    // the navigation: a column, a drawer up to 900 pixels
  sidebarMore { … }                                        // what else belongs into the drawer, below the pages
}
child(router) {}
child(search.dialog) {}
```

The same on a server, where the pages live with Scala EE Remote, and in the browser. An application whose pages have
addresses of its own needs no routes: it asks `DocsCatalog.page(path, language)` for the page, shows
`new DocPageView(page, docs)` and gives the frame its own `path` and `locale`; `DocsSite.paths(docs)` lists the pages, and
`DocsMount(ownsHead = false)` leaves title and description to the application.

The search asks an index of the pages that is made once for each language; Ctrl+K and `/` open it. With a sticky header,
set `--doc-sticky` on `html` to its height and `scroll-padding-top` to the same.

The application serves the library's files, which are resources of its JAR below `scala-ee-docs/` and which `DocsFiles` names:

| File | |
|---|---|
| `docs.css` | the styles; the application links them. They read its design roles (`--color-canvas`, `--color-interactive`, `--font-code` and the others the file's header lists), with fallbacks |
| `docs.js` | what every page needs of the browser, 4 KB (gzip) |
| `examples-ui.js`, `examples-ember.js` | the live examples of UI, 0.5 MB, and of Ember with its editor, 0.6 MB |
| `showpieces.js` | the pieces of the home page and the platforms' charts, 0.2 MB |
| `harbour.svg` | a picture in Ember's examples |

A page loads the programs it needs by itself. `DocsMount(file = name => …)` says at which address the application has each of
them, such as one with a version in it; `/assets/<name>` unless given. The programs keep to a content security policy that
allows scripts and style sheets of the page's own origin only (`script-src 'self'`, `style-src 'self'`) and `style`
attributes.
`DocsMessages.entries` are the German texts of the library's own controls for the application's catalogue.
