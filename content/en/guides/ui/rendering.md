# Rendering on the server

The same tree renders twice: on the server as HTML, so that the page is there before any script has run, and in the browser,
which takes the HTML over instead of building it again.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Rendered.scala#imports
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.{lang, lang_=}
import com.anjunar.scalaee.ui.html.Body.body
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.{DocumentHead, ElementComponent, HeadEntry, Html}
import com.anjunar.scalaee.ui.html.Head.head
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import org.scalajs.dom
```

</details>

## Four ways to mount a tree

| Call | Where | Does |
|---|---|---|
| `UiBrowser.render(container, environment)(component)` | browser | builds the tree below an element that is already there |
| `UiServer.renderToString(environment)(component)` | Node.js | the tree as HTML, without waiting for a future |
| `UiServer.renderToStringAsync(environment, timeoutMs)(component)` | Node.js | the same, after every loader and `fetch` has answered; fails after ten seconds |
| `UiBrowser.boot(document, environment)(component)(fallback)` | browser | claims the server's HTML, then the page is live |

An application without a server uses the first and needs nothing else of this page. `UiServer` runs on Node.js, and from 1.2 on
also [on the JVM](#on-the-jvm).

## The whole document

With a server, the root is the document itself. The head and the body are components like any other:

```scala src=guides/ui/src/main/scala/guides/ui/demo/Rendered.scala#document
/** The whole page, `<html>` included: the server renders it, the browser hydrates it. */
final class ShopDocument(url: String, products: Products)(using ExecutionContext) extends Html:
  private val headEntries = new DocumentHead
  private val shell       = new ShopShell(url, products)

  def status: Int = shell.status

  override def compose(): Unit =
    DocumentHead.provide(headEntries)(using this)
    headEntries.bind(                         // the defaults; a page below may override them
      HeadEntry.charset(),
      HeadEntry.meta("viewport", "width=device-width, initial-scale=1"),
      HeadEntry.title("The shop"),
      HeadEntry.link("stylesheet", "/main.css"),
      HeadEntry.script("boot", "/main.js", "type" -> "module")
    )(using this)
    render(this) {
      lang = "en"
      head {}                                            // the entries are written here
      body { child(shell) {} }
    }
```

The bundle exports one function for each side. The host calls `renderPage` for a request and sends what it answers; the
page's script calls `bootPage`:

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/Entry.scala#entry-imports
import com.anjunar.scalaee.ui.browser.UiBrowser
import com.anjunar.scalaee.ui.ssr.UiServer
import org.scalajs.dom

import scala.concurrent.{ExecutionContext, Future}
import scala.scalajs.js
import scala.scalajs.js.JSConverters.*
import scala.scalajs.js.annotation.JSExportTopLevel
```

</details>

```scala src=guides/ui/src/main/scala/guides/ui/Entry.scala#entry
/** What the bundle exports: one function for the server, one for the browser. */
object Entry:
  private given ExecutionContext = ExecutionContext.global

  @JSExportTopLevel("renderPage")
  def renderPage(url: String): js.Promise[js.Object] =
    val document = new ShopDocument(url, Products())
    UiServer
      // waits for the route's loaders and every fetch
      .renderToStringAsync(UiServer.environment())(document)
      .map { html =>
        js.Dynamic.literal(status = document.status, html = "<!doctype html>" + html)
          .asInstanceOf[js.Object]
      }
      .toJSPromise

  @JSExportTopLevel("bootPage")
  def bootPage(): js.Promise[Unit] =
    val location = dom.window.location
    val url      = location.pathname + location.search + location.hash
    UiBrowser
      .boot(dom.document)(new ShopDocument(url, Products())) { // claims the server's nodes
        Future(dom.window.location.reload())      // only in production, when they do not fit
      }
      .toJSPromise
```

Hydration is exact. The browser's first composition has to produce the elements the server sent. When it does not, the
attempt is undone, the tree is unmounted, and `boot` runs the fallback. In a development build it fails instead, so that the
difference is found.

The host around it is yours: a few lines of Node.js with `node:http`, a servlet on the JVM, or, in a native image, the
engine inside the process. [The blog tutorial](../../tutorial/index.md) builds one.

## On the JVM

> [!IMPORTANT]
> New in 1.2, which is not released yet. [What 1.2 brings](../../start/next.md) says how to try it.

A server on the JVM, or in its native image, renders the pages itself, without a JavaScript engine. The browser's modules are
built for the JVM too, so the pages compile as they are, event handlers included. The project of the pages gets a JVM row beside
the one for Scala.js, and the server depends on that.

```scala src=next/server/src/main/scala/next/Pages.scala#jvm-render
/** The page at `url` as HTML, on the JVM or in its native image: any number at a time. */
def html(url: String, store: Store): Future[String] =
  val environment        = UiServer.environment()
  given ExecutionContext = environment.executionContext          // the page's futures continue in its own turns
  UiServer.renderToStringAsync(environment)(new Document(url, store))
```

Many pages render at once, each in turns of its own. `environment.executionContext`, given to the page, keeps its futures in
them; on Node.js it makes no difference. The markup is the one Node.js writes, and the browser takes it over the same way.

* While it renders, the page must not call the browser (`dom.window`, `js.JSON`), as on Node.js. In place of
  `encodeURIComponent` there is `UriComponent.encode`.
* A mutable value in an `object` is shared by all pages that render at the time.
* A whole `Double` is written `1.0` on the JVM and `1` in JavaScript. A page that shows one formats it.
* A native image has only the languages it is built with. For the calendar's names in German and English:
  `-H:+UnlockExperimentalVMOptions -H:IncludeLocales=de,en`.

A page can also stay on the server, for as long as somebody looks at it: [UI Remote](remote.md).

## What only the browser knows

The server cannot know the size of the window, the time zone, or what `localStorage` holds. A component renders what both
sides know, and fills in the rest once the server's markup has been claimed:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/rendering#what-only-the-browser-knows "component: ui/window-size")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Rendered.scala#window-size
final class WindowSize extends ElementComponent:
  val tagName = "p"

  // What the server renders, and what the browser must render first as well.
  private val size = Property("The server does not know how large your window is.")

  override def compose(): Unit =
    render(this) {
      classes = "demo-result"
      text(size) {}
      Rendering.afterHydration {                       // once the server's nodes are claimed
        if Rendering.isBrowser then follow()
      }
    }

  private def follow(): Unit =
    def measure(): Unit =
      size.set(s"${dom.window.innerWidth.toInt} × ${dom.window.innerHeight.toInt} pixels")
    val listener: js.Function1[dom.Event, Unit] = _ => measure()
    dom.window.addEventListener("resize", listener)
    own(Subscription.onClose(dom.window.removeEventListener("resize", listener)))
    measure()
```

| Expression | Answers |
|---|---|
| `Rendering.isBrowser` | whether there is a window |
| `Rendering.isHydrating` | whether this component still claims the server's nodes |
| `Rendering.afterHydration { … }` | runs once the markup is claimed; at once on a client render |
| `Rendering.browserUrl` | the address the browser shows |
| `afterCompose()` | a method of the component: its nodes are there, for measuring and for listeners of the window |

`if (Rendering.isBrowser)` around a *child* is the mistake to avoid: the browser then builds an element the server did not
send. Change a holder after hydration instead, as above.

What the server knows about the request travels the other way. Provide a `RequestContext` at the root, and a component below
reads a header or asks `isMobile` on both sides: the server fills it from the request, the browser from
`RequestContext.withUserAgent(navigator.userAgent)`.

## Data the page waits for

```scala src=guides/ui/src/main/scala/guides/ui/demo/Rendered.scala#fetch
final class Stock(load: () => Future[Int])(using ExecutionContext) extends ElementComponent:
  val tagName = "p"

  override def compose(): Unit =
    render(this) {
      fetch(load) { count =>
        text(s"$count in stock") {}
      } { _ =>
        text("The stock is not known.") {}
      }
    }
```

`fetch(load)(loaded)(failed)` starts the call when it is composed, and shows nothing until it answers. The server waits for
it, so the HTML contains the answer. In the browser the call runs once more, and its answer claims what the server rendered.
Both answers have to be the same, so give both sides the same data: [Calling the server](server-calls.md) shows how the
answers travel with the page. In a page of the [router](router.md), let the route's loader do this; it has the error page
already.

## The head of the page

Title, description and links to styles belong into `<head>`, but a page far below knows them. The head is a registry:

```scala src=guides/ui/src/main/scala/guides/ui/demo/Rendered.scala#page-head
final class TitledProduct(product: Product) extends ElementComponent:
  val tagName = "article"

  override def compose(): Unit =
    DocumentHead.current(using this).foreach { head =>   // for as long as this page is shown
      head.bind(
        HeadEntry.title(s"${product.name} · The shop"),
        HeadEntry.meta("description", s"Everything about the ${product.name}.")
      )(using this)
    }
    render(this) { heading(1) { text(product.name) {} } }
```

The last entry with a key wins, and when its component goes away, the one before is back. So the product's page overrides the
shop's title, and nothing has to restore it.

| Entry | Key |
|---|---|
| `HeadEntry.title(text)` | one title |
| `HeadEntry.meta(name, content)`, `HeadEntry.property(property, content)` | the name; `property` is the form Open Graph uses |
| `HeadEntry.link(rel, href, attributes*)` | the kind of link |
| `HeadEntry.alternate(language, href)` | the language |
| `HeadEntry.script(key, src, attributes*)`, `HeadEntry.inlineScript(key, source)` | your key |
| `HeadEntry.jsonLd(key, json)` | your key |

| Member of `DocumentHead` | For |
|---|---|
| `bind(entries*)` | as long as the component lives |
| `handle(owner)` | entries that change while it lives: `handle.set(…)` replaces them all |
| `push(entry)` | one entry, until the returned subscription is closed |
| `htmlAttribute(name, value)` | an attribute of `<html>`, such as `lang` |

`ClientAssetsJson.parse(json)` makes head entries of the tags a bundler wrote, whose file names carry a hash.

## A part that may differ

A `HydrationBoundary` limits the damage where a part of the page may differ from what the server sent. Its range is claimed
on its own, and when that fails, only this range is built again on the client. The [rich text editor](ember.md) uses one.

## Testing

Server rendering runs in a test without a browser, on Node.js, with the functions above. See
[Testing](testing.md#a-page-as-the-server-renders-it).

<!-- pages: written by docsSync -->

---

[← Languages](i18n.md) · [Contents](../../SUMMARY.md) · [Windows and notifications →](windows.md)
