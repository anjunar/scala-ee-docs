# 7. The pages

The blog's screens are Scala EE UI components inside `frontend`, rendered to HTML on Node.js and hydrated in the
browser. They load data through chapter 3's REST traits, bind forms straight to chapter 1's domain models, and edit
Markdown with `scalajs-ember`.

## Routes

Each page has a route: a path, and a loader that fetches what the page shows before it is built.

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/BlogRoutes.scala#public-routes
Route.view("/") { context =>
  val search = PostSearch.parse(context.queryParams.get, editorial = false)
  val locale = context.locale.map(_.code).getOrElse("en")
  initial.get(s"list $locale ${search.queryString(includeDefaults = true)}")(
    api.posts(_.list(search.wire(Some(locale))))
  ).map(page => new PostListPage(page, search, actions))
},
Route.view("/posts/:slug") { context =>
  val slug   = context.pathParams("slug")
  val locale = context.locale.map(_.code).getOrElse("en")
  initial.get(s"post $locale $slug")(api.posts(_.read(slug, Some(locale)))).map(new PostPage(_, locale))
},
```

* `Route.view(path)` builds its page from what the loader's future answers. `:slug` is a path parameter.
* The language is the path's first segment, `/en` or `/de`; `context.locale` is the route's language, and the public
  calls ask for the post in it.
* `initial.get(...)` records the answer while the server renders the page and replays it once in the browser
  (chapter 8).

When a loader fails, the router shows the error page of the failure's status:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/BlogRoutes.scala#config
val config: RouterConfig = RouterConfig(
  basePath = "/",
  renderErrorsOnServer = true,
  onFailure = {
    case _: RouteFailure.NotMatched => Some("/not-found")
    case RouteFailure.LoadFailed(error, _) =>
      HttpFailure.status(error) match
        case 503 if !error.isInstanceOf[HttpFailure] && !error.isInstanceOf[WebApplicationException] =>
          // Not an answer of the server: a fault of the page, logged where it ran.
          System.err.println(s"Page failed: $error")
          error.printStackTrace()
          Some("/unavailable")
        case 401 => Some("/sign-in-required")
        case 403 => Some("/forbidden")
        case 404 => Some("/not-found")
        case 400 => Some("/bad-request")
        case _   => Some("/unavailable")
  }
)
```

## A list

The post list holds its rows in a `ListProperty` and shows one element per row:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/PostListPage.scala#list
ul {
  id = "post-list"
  classes = "post-list"
  role = "list"
  foreach(posts) { post =>
    li {
      child(new Article) {
        classes = "post"
        ariaLabelledBy = s"post-${post.id}"
        paragraph {
          classes = "post-date"
          text(post.publishedAt.fold("")(_.toString.take(10))) {}
        }
        div {
          classes = "post-copy"
          lang = post.contentLocale
          heading(3) {
            id = s"post-${post.id}"
            routerLink(s"/posts/${encodeURIComponent(post.slug)}") {
              text(post.title) {}
            }
          }
          when(actions.showSummaries) {
            if (post.summary.exists(_.nonEmpty)) {
              paragraph {
                classes = "post-summary"
                text(post.summary.getOrElse("")) {}
              }
            }
          }
        }
      }
    }
  }
}
```

* `foreach(posts)` places a block per row and follows the list as it changes.
* `routerLink` navigates inside the application, without loading the page again.
* `when(actions.showSummaries)` shows the summaries while the property is true; the button above the list toggles it.
* Attributes such as `ariaLabelledBy`, `lang` and `role` are setters of the element the block belongs to.

## A form over the model

The editor binds a form to the post itself: `form(post) { mountedForm ?=> … }`. Each field names the member it edits,
and the model's constraints are checked as the values change:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/PostEditorPage.scala#title-field
div {
  classes = "post-field"
  label { attr("for", "post-title"); text(i18n"Title") {} }
  val control = input(_.title) { fieldInput ?=>
    id = "post-title"
    attr("aria-describedby", "post-title-errors")
    fieldInput.own(fieldInput.invalid.observe(value => attr("aria-invalid", value.toString)))
  }
  paragraph {
    id = "post-title-errors"; classes = "field-error";
    text(control.messages.map(_.mkString(", "))) {}
  }
}
```

`input(_.title)` is bound to `post.title`; `control.messages` are the field's messages, from `@NotBlank` and `@Size`
on the model, and from the server's answer. Saving checks the form first:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/PostEditorPage.scala#submit
on("submit") { event =>
  event.preventDefault()
  if (!actions.busy.get && !actions.blocked.get && !upload.busy.get && embeddedUpload.get.pending == 0) {
    mountedForm.clearErrors()
    actions.generalError.set("")
    if (mountedForm.validateBindings().nonEmpty) actions.notice.set(BindingFailed)
    else if (!mountedForm.validate()) actions.notice.set(Invalid)
    else if (post.coverImage.get.id.nonEmpty && post.coverAlt.get.forall(_.isBlank)) {
      mountedForm.setServerViolations(Seq(ServerViolation.of(
        I18nRuntime.require.resolveNow(i18n"Describe the cover image."),
        "coverAlt"
      )))
      actions.notice.set(Invalid)
    } else actions.save(() => {
      if (wasNew && !actions.dirty.get) Router.replace(s"/editorial/posts/${post.id.get}/edit")
    })
  }
}
```

`validateBindings()` reports values a field could not convert, `validate()` answers whether every constraint holds,
and `setServerViolations` shows a message at its field. When the server refuses a save with field errors (chapter 4),
the editor hands them to the form the same way, so a message of the server appears where the person can fix it:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/PostEditorPage.scala#server-violations
mountedForm.own(actions.violations.observe(values => mountedForm.setServerViolations(values)))
```

The post's text is edited with scalajs-ember's editor, a field of the same form whose value is Markdown:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/PostEditorPage.scala#editor
val control = editor("content") { document ?=>
  ariaLabelledBy = "post-content-label"
  attr("aria-describedby", "post-content-help post-content-errors")
  showModeActions = false
  markdownMode = sourceMode
  mediaUrlPolicy = PostMarkdown.mediaPolicy
  mediaUploader = PostMarkdown.uploader(api)
  onMediaStatus = status => embeddedUpload.set(status)
  basePlugin()
  headingPlugin()
  listPlugin()
  linkPlugin()
  imagePlugin()
  codePlugin()
  document.own(document.invalid.observe(value => attr("aria-invalid", value.toString)))
}
```

The plug-ins decide what the toolbar offers; `mediaUploader` sends a pasted or dropped image to the API, and
`mediaUrlPolicy` allows only the blog's own image addresses. The
[scalajs-ember guide](../guides/ui/ember.md) explains the editor.

## Two languages

Every text of a page is written in English with the `i18n"…"` interpolator. The German catalog translates it:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/BlogI18n.scala#catalog
private def de(message: RuntimeMessage, translation: String): CatalogEntry =
  I18n.entry(message.key).translations(German -> translation)

val catalog: MessageCatalog = MessageCatalog(
  de(i18n"Check the highlighted fields.", "Prüfe die markierten Felder."),
  de(i18n"German translation", "Deutsche Übersetzung"),
  de(
    i18n"The English source stays unchanged. Save a draft, then publish the translation separately.",
    "Die englische Fassung bleibt unverändert. Speichere einen Entwurf und veröffentliche die Übersetzung anschließend separat."
  ),
  de(
    i18n"The post itself is a draft. Neither language is public yet.",
    "Der Beitrag selbst ist ein Entwurf. Noch ist keine Sprachfassung öffentlich."
  ),
  de(i18n"English source", "Englische Fassung"),
  de(i18n"Save translation", "Übersetzung speichern"),
```

The catalog goes on so for every message of the pages. The configuration names the languages:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/BlogI18n.scala#i18n-config
val config: I18nConfig = I18nConfig(
  resolver = new I18nResolver(catalog),
  supportedLocales = Seq(English, German),
  defaultLocale = English
)
```

A message that is not in the catalog shows in English. The language of a page follows its path, and a switch of the
language changes every text of the page in place. A post's own text comes in the language the API answered in
(chapter 1's `contentLocale`), which a page marks with `lang`.

Next: [8. Rendering on the server](server-rendering.md).

<!-- pages: written by docsSync -->

---

[← 6. Who may do what](permissions.md) · [Contents](../SUMMARY.md) · [8. Rendering on the server →](server-rendering.md)
