# CDI in the tree

With `scala-ee-ui-cdi`, a component asks the [container](../cdi/index.md) for its services instead of getting them through
every constructor above it. Nothing else in the UI needs CDI: an application that passes its services along works without it.

```sbt src=guides/build.sbt#ui-services
lazy val uiServices = project
  .in(file("ui-services"))
  .enablePlugins(ScalaJSPlugin, ScalaEeCdiPlugin) // the container, checked by the build
  .settings(
    reflectionScope               := ReflectionScope.Annotated,
    ReflectTest / reflectionScope := ReflectionScope.Annotated,
    cdiApplication                := true,
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-browser"),
      ee("scala-ee-ui-browser-forms"),
      ee("scala-ee-ui-ssr"),
      ee("scala-ee-ui-cdi"),                    // inject[T] in a component
      ee("scala-ee-ui-rest"),                   // calls of the server that belong to a component
      ee("scala-ee-ui-browser-webauthn"),       // passkeys
      ee("scala-ee-ui-browser-testkit") % Test,
      ee("scala-ee-cdi-testkit") % Test,
      ee("scala-ee-jax-rs-testkit") % Test,     // the server in memory
      munit
    )
  )
```

## Injecting

<details><summary>Imports</summary>

```scala src=guides/ui-services/src/main/scala/guides/services/Beans.scala#imports
import com.anjunar.scalaee.cdi.context.{ApplicationScoped, RequestScoped}
import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}
import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.property.{ListProperty, ReadOnlyProperty, computed}
import com.anjunar.scalaee.rs.client.{ClientBuilder, DeferredCalls}
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.ui.cdi.inject
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.rest.{RenderRequest, RenderRequestFilter}
```

</details>

```scala src=guides/ui-services/src/main/scala/guides/services/Beans.scala#injecting
final class BuyButton(article: String) extends ElementComponent:
  val tagName = "span"

  override def compose(): Unit =
    render(this) {
      val shop = inject[Shop]
      button(s"Buy $article") { onClick(_ => shop.buy(article)) }
    }

final class BasketCount extends ElementComponent:
  val tagName = "span"

  override def compose(): Unit =
    render(this) { text(inject[Basket].size.map(n => s"$n in the basket")) {} }
```

`inject[T]` finds the container through the tree, as any [context](components.md#context) is found, and answers the bean of that type. It
fails at once when there is none, and names the type and the component. Call it while the component composes, inside `render`.

Components are not beans. They live and die with the tree, which no scope of CDI describes, and a component takes its
parameters in its constructor, where the compiler checks them.

## The beans

```scala src=guides/ui-services/src/main/scala/guides/services/Beans.scala#beans
/** What one visitor has chosen: one for a page in the browser, one for each render. */
trait Basket:
  def size: ReadOnlyProperty[Int]
  def add(article: String): Unit

@RequestScoped class BasketState extends Basket:
  private val articles            = ListProperty[String]()
  val size: ReadOnlyProperty[Int] = computed(articles().size)
  def add(article: String): Unit  = articles.add(article)

/** Shared by everybody: it reaches the visitor's basket through a proxy. */
@ApplicationScoped class Shop(basket: Basket):
  def buy(article: String): Unit = if article.nonEmpty then basket.add(article)
```

Two scopes matter in a page:

| Scope | In the browser | On the server |
|---|---|---|
| `@ApplicationScoped`, `@Singleton` | one for the page | one for **all** visitors |
| `@RequestScoped` | one for the page | one for each render |

What belongs to a visitor is therefore `@RequestScoped`, even if the browser shows no difference: a basket, who is signed in, the
state that several components share. The container gives out a proxy, so that a bean which lives longer, as `Shop` does, always
reaches the basket of the render that calls it. The proxy stands for the trait `Basket`; [CDI's guide](../cdi/index.md#scopes) says
when a class without a trait will do.

Each call of a server also has a [request scope](../cdi/index.md#scopes). That is another one: the calls of a page are other
requests than the page itself.

## In the browser

<details><summary>Imports</summary>

```scala src=guides/ui-services/src/main/scala/guides/services/Boot.scala#browser-imports
import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.ui.browser.UiBrowser
import com.anjunar.scalaee.ui.cdi.{Cdi, RenderScopes, RootScope}
```

</details>

```scala src=guides/ui-services/src/main/scala/guides/services/Boot.scala#browser
/** In the browser: one container, and the page is its one request. */
def browser(): Unit =
  val container = SeContainerInitializer().initialize()
  RootScope.page(container)
  val page = new TasksPage
  Cdi.provide(container)(using page)
  UiBrowser.render(dom.document.getElementById("app"))(page)
```

The container starts before the tree. `RootScope.page` makes the page one request, which is active from then on: in the first
composition, in every event handler, and after every answer of the server. `Cdi.provide` hands the container to the root and all
below it.

It also gives the [forms](forms.md) their support, from the container's `Validator` and its message catalogues. With
`scala-ee-validation-cdi`, which comes along, a validator that injects beans works in a form as it does on the server.

For a page that the server has rendered, put `UiBrowser.boot` in place of `UiBrowser.render`.

## On the server

A server renders many pages in one process, and one page waits while another goes on. Each needs a request of its own:

<details><summary>Imports</summary>

```scala src=guides/ui-services/src/main/scala/guides/services/Boot.scala#server-imports
import com.anjunar.scalaee.cdi.se.SeContainer
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.rest.RenderRequest
import com.anjunar.scalaee.ui.ssr.UiServer
```

</details>

```scala src=guides/ui-services/src/main/scala/guides/services/Boot.scala#server
/** On the server: one container for all renders, and a request for each. */
final class Renders(container: SeContainer):
  private val scopes = new RenderScopes(container)       // made at start-up, outside any request

  def render(origin: String, headers: Seq[(String, String)])(
      page: => AbstractComponent
  ): Future[String] =
    val scope       = scopes.begin()
    val environment = scope.environment(UiServer.environment())
    given ExecutionContext = environment.executionContext
    scope
      .run {
        container.select[RenderRequest].get.begin(origin, headers)
        val root = page
        Cdi.provide(container)(using root)
        UiServer.renderToStringAsync(environment)(root)
      }
      .andThen(_ => scope.close())                        // its request-scoped beans go
```

* `RenderScopes` is made once, at the start, where no request is active.
* `begin()` opens a request for one render. `scope.environment` makes an environment whose tasks all run in it: what a `Future`
  or a timer of this page does later still finds this visitor's beans.
* `RenderRequest` gets the address and the headers, for the [calls](server-calls.md#in-a-render-on-the-server) of the page.
* `close()` destroys the request's beans.

The host calls `render` for each request with the page it wants. [Rendering on the server](rendering.md) describes the rest.

## The check at build time

`cdiApplication := true` lets `sbt cdiValidate` check the beans without starting the application: a dependency that nothing
satisfies, or that two beans satisfy, is an error of the build. `inject[T]` is looked up at run time and is not covered, so keep
the calls near the top of a page, where a test that draws it meets them.

## Testing

<details><summary>Imports</summary>

```scala src=guides/ui-services/src/test/scala/guides/services/ServicesSuite.scala#test-imports
import com.anjunar.scalaee.cdi.testkit.CdiTestKit
import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.rs.client.DeferredCalls
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.rs.testkit.RestTestKit
import com.anjunar.scalaee.ui.browser.testkit.{TestRender, TestRoot}
import com.anjunar.scalaee.ui.cdi.Cdi
```

</details>

```scala src=guides/ui-services/src/test/scala/guides/services/ServicesSuite.scala#test
CdiTestKit.of(Reflection.of[BasketState], Reflection.of[Shop]).run { beans =>
  val page = RootScope.page(beans.container)          // the request of the page
  val root = new TestRoot()
  val buy  = new BuyButton("Tea")
  Cdi.provide(beans.container)(using buy)
  TestRender.mount(buy, root)
  root.element.find("button").head.fireClick()
  assertEquals(beans.select[Basket].get.size.get, 1)
  page.close()
}
```

[CDI's test kit](../cdi/index.md#testing) starts a container with the beans you name. `.mock[T](instance)` puts a stand-in in
place of a bean, for example a client that calls a [server in memory](server-calls.md#testing).

<!-- pages: written by docsSync -->

---

[← Calling the server](server-calls.md) · [Contents](../../SUMMARY.md) · [Passkeys →](webauthn.md)
