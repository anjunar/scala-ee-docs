# Handover: where the documentation stands and what comes next

State of 2026-12-12. Every section of the English pages is written: the start, the guides of all members, the tutorial, the
reference and the background. The UI part has the detail of the old scalajs-ui and scalajs-ember pages: 51 pages with 75
live examples. How pages and examples work is in the [README](README.md); read it first.

## What exists

| Part | State |
|---|---|
| `content/en/index.md`, `start/` | the start page, the quickstart, "The family"; code from `examples/quickstart` |
| `content/en/guides/` | a guide per member (Reflection, Property with the Property Policy, CDI, Validation, JSON Mapper, Servlet, JAX-RS, ORM, UI, Security, Mail, WebSocket); code from `examples/guides` |
| `content/en/guides/ui/` | 30 pages on Scala EE UI (`examples/guides/ui`, the live examples in its `demo` package) and 21 on scalajs-ember 2.0 (`ember.md` and `ember/`, `examples/guides/ember`) |
| `content/en/tutorial/` | the blog in nine chapters, from the model to the three platforms; code from `examples/blog` |
| `content/en/reference/` | annotations, build plug-ins (keys and defaults), diagnostic codes (R, C, V, ORM, WS, SE), modules |
| `content/en/background/` | the decisions, the platforms with the blog's measurements, Scala EE beside Jakarta EE |
| `examples/quickstart` | `shared` (JVM and Scala.js), `server`, `client`; 2 tests; checked in Chromium |
| `examples/guides` | one module per member; compiled and tested by `examplesCheck` |
| `examples/blog` | a copy of `scala-ee-blog-projekt` at `22e9749` (its `README.md` says so), with snippet markers and six comments that named the original application rewritten; `examplesCheck` runs `backend/cdiValidate`, `compile`, `client/fastLinkJS` |
| `site/` | the library `scala-ee-docs-site` 1.1.0-SNAPSHOT, published to the local Ivy repository |
| `app/`, `tools/` | the site on its own: `sbt assets`, `npm run serve` (port 8140), `npm run check`, `npm run export` |
| The stack's `tenant-docs` | on Scala EE UI, shows these pages through the library (`_stack/tenant-docs`) |

After a change of the pages that the docs tenant should show: `sbt site/publishLocal` here, then `sbt frontendAssets`
in `tenant-docs`.

## The navigation

Built anew on 2026-12-12 so that the guides can grow (many more pages for CDI, JAX-RS and the ORM are planned):
`SUMMARY.md` is a tree of areas, guides, groups and pages (README, "Where a page stands"). `DocsCatalog` answers where a
page stands and what the navigation shows for it (`DocPlace`, `DocScope`), `DocsSections`, `DocsSidebar`, `DocsNavigation`,
`DocsSearch` and `DocPageView` show it. A member with one page today becomes a guide with a list of its own as soon as
`SUMMARY.md` lists pages below that page; nothing else has to change.

## Where the facts come from

Every statement was checked against the member's code or its own documents, and the measurements are the ones those
documents record:

* Annotations: the members' annotation classes (parameters and defaults as declared).
* Build keys: the four plug-ins' `autoImport` and their `projectSettings`.
* Diagnostic codes: Reflection's `ARCHITECTURE.md` 12.5, CDI's and Validation's architecture documents, the ORM's
  `OrmValidator`, WebSocket's and Security's sources.
* Platform numbers: `scala-ee-blog-projekt/bench/README.md`; CDI against Weld: CDI's `docs/differences-from-weld.md`;
  the ORM against Hibernate: the ORM's `docs/g3/report.md`.

When a member changes, these pages change with it; the tables of the reference are the ones most likely to drift.

## What could come next

1. **German pages** as `content/de` (the site falls back to English page by page).
2. **Scaladoc** on the site: no member's release builds it yet; the reference says `sbt doc` in each repository.
3. **The blog example** follows `scala-ee-blog-projekt` by hand: after a change there, copy it again and keep the
   markers (the labels the pages use are listed by `grep -rn "// #" examples/blog`).

## Rules that are settled

* English first.
* Every Scala and sbt block is code of `examples/`, compiled and tested: `sbt docsCheck` and `sbt examplesCheck` must
  pass. mdoc was dropped: it compiles a block by itself and runs no build plug-in, and nearly every example of the
  family needs Reflection's or CDI's.
* A guide's examples share one build, `examples/guides/`, with a module per member.
* The pages describe the 1.1 line. The version is named once per build (`scalaEe`); at the release it becomes `1.1.0`,
  the `dependencyOverrides` for Reflection go, and the notes about the local Ivy repository in `start/quickstart.md`
  and `start/family.md` go with them.
* The style of the family's documents: plain, precise sentences, no marketing, a claim only where it was checked.

## Findings on the way, for the members

* **CDI warns about the contract's trait.** `cdiValidate` prints C301 for `@Path` on a trait, which is the family's own
  pattern for a REST contract (the quickstart and the blog both show it). Better, CDI does not warn where the
  annotation is JAX-RS's.
* **CDI's test kit and C191.** A test whose discovery finds `TestKitExtension` reports C191.
* **Property's containment needs `self =>`** in the model class; the guide shows it, the compiler's message does not
  point there.
* **JAX-RS `Links.to` on a contract trait** fails with "not a resource class of this application", so a typed link
  names the resource class (`Links.to[Notes]`, not `Links.to[NotesApi]`) although the contract is the natural place.
  The blog writes its links as strings.
* **The ORM's identity map after a rollback.** An insert that was rolled back is still answered by the same session's
  identity map.
* **Scala EE UI, `DataGrid` over an empty remote list** breaks the hydration ("There is no further DOM node"). The example
  loads its first page on the server.
* **Scala EE UI, `ComboBox`**: the stylesheet has no rule for `.ui-combo-box__item.is-selected`.
* **Scala EE UI, JavaFX 1.0.0 on Maven Central**: the POMs of `scala-ee-ui-javafx` and `-javafx-controls` name OpenJFX twice,
  once with the classifier `win`, so an application on Linux or macOS gets the JARs of Windows as well.
* **Scala EE UI, small things**: `bindSelectedItem` has no overload for a Property; the label of `inputContainer` is a
  `div`, so a click on it does not focus the field.
* **`@anjunar/scalajs-ui`'s editor styles**: `.scalajs-ui-editor__surface :is(th, td)` sets `text-align: left` and hides
  the alignment of a table's column; the toolbar grows in a host without a height while `showModeActions = false`. This
  site's `docs.css` mends both for its examples.
* **scalajs-ember 2.0 speaks German in places**: the errors of the core, the reasons of the link and image policies, the
  diagnostics of Markdown and HTML, and `LinkDialog` and `ImageDialog`.
* **scalajs-ember 2.0, `UnknownNodePolicy.Preserve`** refuses an unknown node inside a paragraph, because
  `UnsupportedNode` counts as a block. A foreign mention therefore makes a document unreadable.
* **Scala EE UI has no SVG.** Its hosts create elements with `createElement` only, so the module map is HTML and CSS.
* **`ElementComponent` for an element by name.** The Markdown view needs `pre`, `code`, `table`, `em` and the like;
  the site has a one-line `Tag(name)` for them, as Scala EE UI's own site has `AppElement`.
* **Scala EE UI, a router's path before it is mounted.** A header or a navigation composed before the outlet reads
  `router.state` as `/`, so its content differs from the server's HTML and the hydration fails. `DocsPath` works around
  it; better, the router resolves its start URL when it is made.
* **Scala EE UI, `setAttribute` inside a component class** is the component's own member and not the DSL's, so it writes to
  the component's root instead of the innermost element, without a word. Write `AttributeDsl.setAttribute` there.
* **scalajs-ember 2.0's README** links the old pages `docs.anjunar.com/en/scalajs-ember/*`, which this site replaces
  with `guides/ui/ember`.
* **The blog does not use the Property Policy**; its permissions are role checks in the resources. The guide of the
  policy has its own example.

## Open with the owner

* The old pages of the docs site (scalajs-ui 1.x, scala-reflect, scala-universe, json-mapper, the DDL manager,
  hibernate-i18n, scalajs-ember 1.x) left `tenant-docs` with scalajs-ui. Their addresses answer 404 once this state is
  released; whether they get redirects is his.
* Where the site on its own (`npm run export`) is hosted, if anywhere beside the docs tenant.
* The repository is local only: no remote, nothing pushed.
