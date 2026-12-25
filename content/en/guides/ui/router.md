# Router

The router turns the address into a page. A route loads what its page needs and answers the component; the router renders
it, on the server and in the browser, and keeps history, links and the HTTP status in step.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Routing.scala#imports
import com.anjunar.scalaee.property.{Property, ReadOnlyProperty}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Nav.nav
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.{Route, RouteContext, RouteFailure, Router, RouterConfig}
import com.anjunar.scalaee.ui.router.Router.routerOutlet
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
```

</details>

The artifact is `scala-ee-ui-browser-router`.

## Routes

```scala src=guides/ui/src/main/scala/guides/ui/demo/Routing.scala#routes
/** The pages of the shop. A route loads what its page shows, and answers the page. */
final class ShopRoutes(products: Products)(using ExecutionContext):

  val routes: Seq[Route] = Seq(
    Route.view("/") { _ =>
      Future.successful(Route.component { heading(1) { text("Welcome") {} } })
    },
    Route.view(
      "/products",
      children = Seq(
        Route.view(":id", constraints = Map("id" -> (_.forall(_.isDigit)))) { context =>
          products.find(context.pathParams("id").toInt).map(new ProductPage(_))
        }
      )
    ) { context =>
      products.list().map(new ProductsPage(_, context.queryParams.get("sort")))
    },
    Route.error("/not-found", status = 404) { context =>
      Future.successful(Route.component {
        heading(1) { text("No such page") {} }
        paragraph { text(s"${context.failure.map(_.state.path).getOrElse("It")} does not exist.") {} }
      })
    },
    Route.error("/failed", status = 500) { _ =>
      Future.successful(Route.component { heading(1) { text("Something went wrong") {} } })
    }
  )
```

A route has a path, a loader and, where it has pages below it, children. The loader gets a `RouteContext` and answers a
`Future[AbstractComponent]`. A page that has nothing to wait for answers `Future.successful`; `Route.component { … }` makes
a component of a block, so that a small page needs no class.

| Declaration | Meaning |
|---|---|
| `Route.view(path, constraints, children)(load)` | a page |
| `Route.error(path, status, children)(load)` | a page that stands for a failure, with the HTTP status it answers |
| `Route.route(path, …, status)(load)` | the general form of both |

| Path | Matches |
|---|---|
| `/products` | exactly this path |
| `:id` | one segment, which becomes the parameter `id` |
| `*` | the rest of the path, as the parameter `*` |
| `constraints = Map("id" -> (_.forall(_.isDigit)))` | only where the parameter passes the test; otherwise the next route is tried |
| a child with the path `""` | the page that stands in the parent's outlet when the address ends at the parent |

Routes are tried in their order, and the first that fits wins. A child's path is joined to its parent's. Try the routes
above; the last two addresses have no route:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/router#routes "component: ui/routes")

## What a loader gets

| Member of `RouteContext` | Contains |
|---|---|
| `pathParams` | the parameters of this route and of the routes above it |
| `queryParams` | the query: `apply(name)`, `get(name)`, `getAll(name)`, `contains(name)` |
| `path` | the application's path, without base path and locale |
| `browserPath`, `url` | the path as the browser shows it, and with query and fragment |
| `locale` | the locale in the address, when the application has [languages](i18n.md) |
| `failure` | on an error page, what went wrong |
| `signal` | the browser's `AbortSignal`, which fires when the visitor leaves before the loader is done |

The query belongs to the page: when it changes, the loader runs again, with the new values. A change of the fragment alone
only scrolls, and the page keeps its state.

## The application's frame

```scala src=guides/ui/src/main/scala/guides/ui/demo/Routing.scala#shell
/** The frame around the pages. */
final class ShopShell(url: String, products: Products)(using ExecutionContext) extends ElementComponent:
  val tagName = "div"

  private val router = new Router(ShopRoutes(products).routes, url, Shop.config)

  /** For the server's answer. */
  def status: Int = router.responseStatus.get

  override def compose(): Unit =
    Router.provide(router)(using this)                   // links and outlets below find it
    render(this) {
      classIf("is-loading", router.loading)
      nav {
        routerLink("/", activeClass = "here") { text("Home") {} }
        routerLink("/products", activeClass = "here") { text("Products") {} }
      }
      child(router) {}                                   // the page of the current address
    }
```

The router is a component. It stands where the page stands, and the frame around it stays when the page changes. A link in
the frame is composed before the router's own place in the tree, so the frame provides the router itself, with
`Router.provide`.

`Router.router(routes, initial, config)` is the short form for an application whose links are all below the router.

| Member of `Router` | Meaning |
|---|---|
| `state` | the current `RouterState` as a holder: `path`, `browserPath`, `matches`, `queryParams`, `hash`, `locale` |
| `loading` | `true` from the start of a navigation until its page is there |
| `responseStatus` | the HTTP status of what is shown |
| `onPageLoad`, `onPageResolved` | listeners for both ends of a navigation; a navigation that another overtakes has no second |
| `navigate(path, replace = false)` | goes to a page of the application |
| `hrefFor(path)`, `appPathFor(path)` | adds and removes base path and locale |
| `localizedPath(path, locale)` | the same page in another language |

A component below the router reaches it with `Router.current` or `Router.requireCurrent`. `Router.navigate("/cart")` and
`Router.replace("/cart")` are the two that are needed most.

While a loader runs, the page before stays on the screen. `loading` is there to show that something is under way.

## Links

`routerLink("/products/42") { … }` renders an ordinary `<a href>`. A plain click becomes a navigation without a new
document; with a modifier key, or from another mouse button, it is the browser's click, so that "open in a new tab" works.
Without JavaScript the link works as well, since the server renders the page it points to.

The link carries the class `active` while its page, or a page below it, is shown; `activeClass` names another. The link to
`/` is active on the start page only. `href` follows the base path and the current language.

## Pages as a contract

> [!NOTE]
> New in Scala EE UI 1.2.

The pages of an application can be a trait, as a REST service is one: a method per page, with what its address carries as
parameters.

```scala src=next/server/src/main/scala/next/Pages.scala#pages-imports
import com.anjunar.scalaee.ui.router.{At, Page, PageContract, QueryValue, RouteFailure, RouterConfig}
```

```scala src=next/server/src/main/scala/next/Pages.scala#pages-contract
final case class Filter(q: String = "", page: Int = 1) derives QueryValue

trait Pages:
  @At("/")
  def tasks(filter: Filter = Filter()): Page

  @At("/tasks/:id")
  def task(id: UUID): Page

  @At("/not-found", status = 404)
  def notFound: Page

object Pages extends PageContract[Pages]
```

One class makes the pages. A method answers the component once its data is there; it finds the `RouteContext` as a `using`
value when it needs one:

```scala src=next/server/src/main/scala/next/Pages.scala#pages-implementation
final class TaskPages(store: Store)(using ExecutionContext) extends Pages:
  def tasks(filter: Filter): Page = store.search(filter.q, filter.page).map(new TaskListPage(_, filter))
  def task(id: UUID): Page        = store.read(id).map(new TaskPage(_))
  def notFound: Page              = Future.successful(new NotFoundPage)
```

The router's table comes from it, and an error page is named by its method as well:

```scala src=next/server/src/main/scala/next/Pages.scala#pages-router
val config = RouterConfig(
  renderErrorsOnServer = true,
  onFailure =
    case RouteFailure.NotMatched(_) => Some(Pages(_.notFound).path)
    case _                          => None
)

def router(store: Store, url: String)(using ExecutionContext): Router =
  new Router(Pages.routes(new TaskPages(store)), url, config)
```

A link is a call of its page. So are `Router.navigate`, `Router.replace`, `hrefFor` and `localizedPath`:

```scala src=next/server/src/main/scala/next/Pages.scala#pages-links
tasks.foreach { task =>
  li { routerLink(Pages(_.task(task.id.get))) { text(task.title) {} } }               // /tasks/0193…
}
routerLink(Pages(_.tasks(filter.copy(page = filter.page + 1)))) { text("Next") {} }  // /?q=tea&page=2
```

Take a page out of the trait, or change what it needs, and every link to it is a compile error. An address whose values cannot
be read, `/tasks/abc` where a `UUID` belongs, is answered as "not found" before a page loads anything.

| Parameter | Stands in the address as |
|---|---|
| named in the path, `:id` | a segment; `*path` at the end is the rest of the path |
| any other | a parameter of the query. An `Option` may be missing, a `Seq` repeats, and a default that a link leaves out stays out |
| `String`, `Int`, `Long`, `Boolean`, `UUID` | what it says |
| an enum that `derives PathValue`, a case class that `derives QueryValue` | its case; its members, each a parameter of the query |
| of any other type | what a given `PathValue.of(write)(read)` makes of it |

`@At("/tasks/:id", inside = "tasks")` puts a page into the outlet of another, see [below](#pages-inside-pages). Routes and links
with a path as text stay.

## Pages inside pages

```scala src=guides/ui/src/main/scala/guides/ui/demo/Routing.scala#pages
final class ProductsPage(products: Seq[Product], sort: Option[String]) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      heading(1) { text("Products") {} }
      val shown = if sort.contains("name") then products.sortBy(_.name) else products
      nav {
        shown.foreach { product =>
          routerLink(s"/products/${product.id}") { text(product.name) {} }
        }
      }
      routerOutlet()                                   // where the child route's page stands
    }

final class ProductPage(product: Product) extends ElementComponent:
  val tagName = "article"

  override def compose(): Unit =
    render(this) { heading(2) { text(product.name) {} } }
```

A parent's page says where its children's pages stand, with `routerOutlet()`. At `/products` the outlet is empty, at
`/products/42` the product's page stands in it. Every loader of the chain gets the parameters of the ones above it.

## Errors

```scala src=guides/ui/src/main/scala/guides/ui/demo/Routing.scala#config
object Shop:
  val config: RouterConfig = RouterConfig(
    basePath = "",                             // "/shop" when the application lives below it
    onFailure = {                                        // which error page answers for what
      case _: RouteFailure.NotMatched => Some("/not-found")
      case _: RouteFailure.LoadFailed => Some("/failed")
    },
    renderErrorsOnServer = true          // the server answers the error page with its status
  )
```

An address without a route is a `RouteFailure.NotMatched`, a loader that fails a `RouteFailure.LoadFailed` with the error
and its context. `onFailure` names the error page for each. It is a *forward*: the address the visitor asked for stays in
the address bar, the page finds it in `context.failure`, and the response has the status of the error page. An error route
that declares the status 200 is refused, since a missing page that answers `200` ends up in a search engine's index.

| Field of `RouterConfig` | Default | Meaning |
|---|---|---|
| `basePath` | the `<base>` of the document | the prefix the application lives below |
| `onFailure` | none | the path of the error page for a failure |
| `fallback` | a plain notice | what is shown when there is no error page, or when the error page fails itself |
| `renderErrorsOnServer` | `false` | whether the server renders the error page for a failed loader. With `false` the render fails, and the host decides |

## Languages in the address

When the application's root has an [`I18nRuntime`](i18n.md), the first segment of the address may name the language:
`/de/products`. The router removes it before it matches, sets the runtime's locale, and adds it to every link. Routes never
mention a language. `Router.localeOf(url, config, i18n)` reads the language for the runtime the root starts with, and a
language switch is a navigation to the same page with another prefix.

From Scala EE UI 1.4 on, `RouterConfig(localeInPath = false)` leaves the language out of every address the router writes, for a site in
one language or one that keeps the visitor's language elsewhere. An address that names a language is still read.

## On the server, then in the browser

The server waits for the loaders, since the render's futures are part of the page. In the browser the same loaders run
again while the server's markup is claimed. One that answers at once fits the markup and adopts it. One that is still
running keeps the server's page on the screen, and the page is built anew when it answers. To avoid that second load, let
the loader find its answer in the page: [Calling the server](server-calls.md) shows how the answers travel with it.

A loader that fails while the page is hydrated leaves the server's page as it is and reports the error. The visitor saw a
good page, and keeps it.

## Testing routes

The routes are plain values, and the server render needs no browser, so a test asks for an address and reads the page:

```scala src=guides/ui/src/test/scala/guides/ui/PageSuite.scala#render
/** What the server's handler does for an address: the HTML, and the status it belongs to. */
private def page(url: String): Future[(Int, String)] =
  val document = new ShopDocument(url, Products())
  UiServer
    .renderToStringAsync(UiServer.environment())(document)
    .map(html => (document.status, "<!doctype html>" + html))
```

```scala src=guides/ui/src/test/scala/guides/ui/PageSuite.scala#routes-test
test("a page below a page"):
  page("/products/42?sort=name").map { (status, html) =>
    assertEquals(status, 200)
    assert(html.contains("<h1>") && html.contains("Kettle"), html)
    assert(html.indexOf("Cup") < html.indexOf("Teapot"), html) // sorted as the query asks
  }

test("an address without a page"):
  page("/products/teapot").map { (status, html) =>
    assertEquals(status, 404)
    assert(html.contains("/products/teapot does not exist."), html)
  }

test("a page whose data is missing"):
  page("/products/7").map { (status, html) =>
    assertEquals(status, 500)
    assert(html.contains("Something went wrong"), html)
  }
```

`RouteMatcher.resolve(routes, path)` answers the chain alone, without rendering.

<!-- pages: written by docsSync -->

---

[← Statements](statements.md) · [Contents](../../SUMMARY.md) · [Languages →](i18n.md)
