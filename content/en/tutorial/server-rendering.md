# 8. Rendering on the server

Public blog pages arrive as complete HTML straight from Node.js — immediately readable by users and crawlers before
JavaScript executes. Once loaded, the browser hydrates the existing DOM using the exact same UI components and replays
the embedded initial API snapshot without flickering or refetching.

## The page on the server

The module `frontend` is linked twice: for the browser, and as an ES module that the server imports on Node.js. Its
entry for the server renders a page to HTML:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/Main.scala#render
/** Renders the page at `url` with the answers of the API at `apiOrigin`; `publicOrigin` is the site's public address,
  * which the page's links to itself name. Answers `{html, status}`.
  */
@JSExportTopLevel("renderPage")
def renderPage(url: String, apiOrigin: String, publicOrigin: String): js.Promise[js.Object] =
  val document = new BlogDocument(url, new BlogApi(Some(apiOrigin)), publicOrigin)
  UiServer
    .renderToStringAsync(UiServer.environment(i18nFor(url)), timeoutMs = 10000)(document)
    .map(html => js.Dynamic.literal(html = "<!doctype html>" + html, status = document.responseStatus))
    .toJSPromise
```

* `BlogDocument` is the whole document: `<head>` with the title, the styles and the browser's script, and `<body>`
  with the page.
* `renderToStringAsync` builds the tree and waits, up to ten seconds, for the futures it started: the route's loader
  calls the API, the page is built from its answer, and then the HTML is written.
* `responseStatus` is the status of the page: 404 for a post that does not exist, so the server answers with it.
* The render calls the API over HTTP on the server's own address, `apiOrigin`; the client's filter puts that address
  in front of every path (chapter 3).

The server's servlet for pages imports the module once and renders each public page:

```scala src=blog/backend/src/main/scalajs/com/anjunar/blog/server/web/PageRenderer.scala#render-node
val origin = s"http://127.0.0.1:${config.port}"
val result = Direct.await(loaded.renderPage(url, origin, config.publicOrigin).asInstanceOf[js.Promise[js.Dynamic]])
RenderedPage(result.html.asInstanceOf[String], result.status.asInstanceOf[Int])
```

`Direct.await` waits for the promise in direct style: the request's code reads as if it blocked, while Node.js's
event loop serves other requests, the render's own API calls among them. At most eight renders run at once; beyond
that a page answers 503. Account and editorial pages are not rendered: the server sends a small shell, and the browser
renders those pages itself.

## The answer the page was rendered from

The browser must build the same tree the server rendered, from the same data, or the page would flicker or differ.
So the server records the one public answer a page was rendered from, and puts it into the document:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/InitialPageData.scala#get
/** `call`'s answer, named `request`: recorded on the server, replayed once in the browser. */
def get[T](request: String)(call: => Future[T])(using token: TypeToken[T], ec: ExecutionContext): Future[T] =
  require(InitialPageData.publicRequest(request), "Only public post answers belong in the initial state")
  if replaying then
    val saved = pending.filter(_.request == request)
      .getOrElse(throw new IllegalStateException("The initial answer does not match the route"))
    pending = None
    if saved.status == 200 then
      Future.successful(BlogJsonClient.mapper.read[T](JsJson.fromJs(js.JSON.parse(saved.body))))
    else Future.failed(new HttpFailure(saved.status))
  else
    val answer = call
    if recording then
      answer.onComplete {
        case Success(value) =>
          val body = js.JSON.stringify(JsJson.toJs(BlogJsonClient.mapper.write(value)))
          encoded.set(InitialPageData.encode(PageSnapshot(url = url, request = request, status = 200, body = body)))
        case Failure(error) =>
          // A failure is replayed too: the browser's first render shows the same error page.
          encoded.set(InitialPageData.encode(PageSnapshot(url = url, request = request, status = HttpFailure.status(error))))
      }
    answer
```

On the server `get` calls the API and records the answer, failures included. In the browser it answers the same
request once from the record, so the first render needs no call; later navigation asks the server again.

## Taking the page over

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/Main.scala#hydrate
val result = embedded match
  case None => mountFresh() // Account and editorial pages: the server sends the shell.
  case Some(node) =>
    var attempt = Option.empty[UiBrowser.Hydration[BlogPage]]
    val hydrated =
      try
        val initial   = InitialPageData.replay(node.getAttribute("data-state"), url)
        val hydration = UiBrowser.hydrate(root, UiBrowser.environment(i18nFor(url)))(new BlogPage(api, initial, actions))
        attempt = Some(hydration)
        hydration.complete().map(_ => initial.finish())
      catch case NonFatal(error) => Future.failed(error)
    hydrated.recoverWith { case NonFatal(error) =>
      attempt.foreach(_.abandon())
      dom.console.warn("Hydration failed; rebuilding the page.", error.getMessage)
      mountFresh()
    }
// The snapshot is bootstrap data. Removing it also releases the serialized answer.
result.andThen { case _ => embedded.foreach(_.remove()) }
```

* With a recorded answer in the page, `UiBrowser.hydrate` builds the tree and claims the server's elements instead of
  creating new ones. Event handlers attach to them, and the page is live without being drawn again.
* Without one (the shell of an account or editorial page), `UiBrowser.render` builds the page in the empty element.
* When hydration fails, because the HTML does not match the tree, the browser abandons it and renders the page anew,
  so a person always gets a working page.
* The record is removed from the document afterwards; it was only for the first render.

## What the platforms do

Pages are rendered on the server on Node.js only, where the server and the pages run in one process. On the JVM and in
the native image the server answers the shell for every page, and the browser renders it. Chapter 9 measures both.

Next: [9. Three platforms](platforms.md).

<!-- pages: written by docsSync -->

---

[← 7. The pages](pages.md) · [Contents](../SUMMARY.md) · [9. Three platforms →](platforms.md)
