# Handover: where the documentation stands and what comes next

State of 2026-12-11. The structure, the start page, the quickstart and "The family" are written; the tutorial, the
guides, the reference and the background are overview pages that say what they will hold. This note is for the thread
that writes them. How pages and examples work is in the [README](README.md); read it first.

## What exists

| Part | State |
|---|---|
| `content/en/index.md`, `start/quickstart.md`, `start/family.md` | written; every code block comes from `examples/quickstart` |
| `content/en/{tutorial,guides,reference,background}/index.md` | overviews: what the section will hold |
| `examples/quickstart` | complete build: `shared` (JVM and Scala.js), `server`, `client`; 2 tests; checked in Chromium |
| `site/` | the library `scala-ee-docs-site` 1.1.0-SNAPSHOT, published to the local Ivy repository |
| `app/`, `tools/` | the site on its own: `sbt assets`, `npm run serve` (port 8140), `npm run check`, `npm run export` |
| The stack's `tenant-docs` | on Scala EE UI, shows these pages through the library (`_stack/tenant-docs`, commit `aea9128`) |

After a change of the pages that the docs tenant should show: `sbt site/publishLocal` here, then `sbt frontendAssets`
in `tenant-docs`.

## What to write next, in this order

1. **Guides**, one directory per member under `content/en/guides/<id>/` (`reflection`, `property`, `cdi`, `validation`,
   `json-mapper`, `servlet`, `jax-rs`, `orm`, `ui`, `security`, `mail`, `websocket`; the ids of `Family.scala`, so the
   module map links each guide by itself once `guides/<id>/index.md` exists). Each guide has the five parts
   `guides/index.md` names. Start from the member's own guide, which is accurate and current, and rewrite it for a
   reader of this site: shorter, examples first, recipes at the end.

   | Member | Start from (in its repository) |
   |---|---|
   | Reflection | `docs/guide/user-guide.md`, `framework-authors.md` |
   | Property | `docs/guide.md`; the policy: `docs/policy/ARCHITECTURE.md` |
   | CDI | `README.md`, `docs/differences-from-weld.md` |
   | Validation | `README.md` |
   | JSON Mapper | `docs/guide.md` |
   | Servlet | `docs/guide.md`, `docs/differences-from-undertow.md` |
   | JAX-RS | `docs/guide.md`, `docs/differences-from-resteasy.md` |
   | ORM | `README.md`, `docs/ARCHITECTURE.md` (no user guide yet: the largest piece of writing) |
   | UI | `docs/guide/getting-started.md`, `concepts.md`; components: the demo pages of its `site/` |
   | Security, Mail, WebSocket | `README.md` each |

2. **Tutorial**: the blog of `IdeaProjects/scala-ee-blog-projekt`, in the nine chapters `tutorial/index.md` lists. Its
   code becomes `examples/blog` (or the pages name the blog project's files, if the project moves into `examples/`).
3. **Reference**: tables of annotations, plug-in keys and diagnostic codes per member. The codes are in each
   architecture document (CDI 12.5, Reflection's `api-1.0.md`); Scaladoc is not built yet by any member's release.
4. **Background**: decisions, platforms with the blog's measurements (`scala-ee-blog-projekt/bench/README.md`), and
   Scala EE beside Jakarta EE (the "differences from" documents are the source).

## Rules that are settled

* English first; German later as `content/de` (the site falls back to English page by page).
* Every Scala and sbt block is code of `examples/`, compiled and tested: `sbt docsCheck` and `sbt examplesCheck` must
  pass. The first plan named mdoc; it was dropped because mdoc compiles a block by itself and runs no build plug-in,
  and nearly every example of the family needs Reflection's or CDI's.
* A guide's examples share one build, `examples/guides/` with a module per member, unless a guide needs a build of its
  own to show (as the quickstart does).
* The pages describe the 1.1 line. The version is named once per build (`scalaEe`); at the release it becomes `1.1.0`,
  the `dependencyOverrides` for Reflection go, and the notes about the local Ivy repository in `start/quickstart.md`
  and `start/family.md` go with them.
* The style of the family's documents: plain, precise sentences, no marketing, a claim only where it was checked.

## Findings on the way, for the members

* **CDI warns about the contract's trait.** `cdiValidate` prints C301 for `@Path` on a trait ("CDI ignores type-level
  annotations on traits"), which is the family's own pattern for a REST contract. The quickstart explains it away in a
  note; better, CDI does not warn where the annotation is JAX-RS's, or JAX-RS's CDI module says so.
* **Scala EE UI has no SVG.** Its hosts create elements with `createElement` only, so the module map is HTML and CSS.
  A diagram with edges needs `createElementNS` in the browser host and the server's writer.
* **`ElementComponent` for an element by name.** The Markdown view needs `pre`, `code`, `table`, `em` and the like;
  the site has a one-line `Tag(name)` for them, as Scala EE UI's own site has `AppElement`. A generic element in the
  library would serve both.

## Open with the owner

* The old pages of the docs site (scalajs-ui 1.x, scala-reflect, scala-universe, json-mapper, the DDL manager,
  hibernate-i18n, scalajs-ember 1.x) left `tenant-docs` with scalajs-ui. Their addresses (`/en/scalajs-ui/table` and
  so on) answer 404 once this state is released, and the main site's open-source pages still link them
  (`OpenSourceProjects`, `DocumentationRedirect`). Whether they get redirects or the main site's pages change is his.
* scalajs-ember 2.0 has no place in the pages yet: a guide of its own, or a chapter of the UI guide.
* Where the site on its own (`npm run export`) is hosted, if anywhere beside the docs tenant.
* The repository is local only: no remote, nothing pushed.
