# Testing

Components run without a browser. A test mounts them on nodes that record what is written to them, presses their buttons,
and reads the result, on Node.js, in milliseconds.

```scala src=guides/build.sbt#ui title=build.sbt
lazy val ui = project
  .in(file("ui"))
  .enablePlugins(ScalaJSPlugin, ScalaEeReflectionPlugin)
  .settings(
    reflectionScope := ReflectionScope.Annotated, // the models a typed form binds carry @reflect
    libraryDependencies ++= Seq(
      ee("scala-ee-ui-browser"),                // components, the HTML DSL, the DOM, hydration
      ee("scala-ee-ui-ssr"),                    // the same tree as HTML, on Node.js
      ee("scala-ee-ui-browser-router"),         // addresses and pages
      ee("scala-ee-ui-browser-viewport"),       // windows, notifications, overlays
      ee("scala-ee-ui-browser-controls"),       // tabs, calendar, carousel, table, grid, list
      ee("scala-ee-ui-browser-charts"),         // charts: lines, bars, or both
      ee("scala-ee-ui-browser-forms"),          // forms over a model, checked by Scala EE Validation
      ee("scala-ee-ui-browser-webauthn"),       // passkeys
      ee("scala-ee-ui-rest"),                   // calls that belong to a component
      ee("scala-ee-ui-browser-testkit") % Test, // nodes without a DOM, for tests on Node.js
      ee("scala-ee-ui-testkit") % Test,         // a clock the test moves
      munit
    )
  )
```

## A component

```scala src=guides/ui/src/test/scala/guides/ui/UiSuite.scala#test-imports
import com.anjunar.scalaee.ui.browser.testkit.{TestRender, TestRoot}
```

```scala src=guides/ui/src/test/scala/guides/ui/UiSuite.scala#test
val root = new TestRoot()                         // nodes without a DOM, which record what is written to them
TestRender.mount(new Counter, root)
val increment = root.element.find("button").head
assertEquals(increment.textContent, "Increment")
increment.fireClick()
assert(root.html.contains("Count: 1"), root.html)
```

`TestRoot` stands for the browser. `root.element` is the element everything is rendered into.

| Expression | Is |
|---|---|
| `root.html` | what was rendered, as HTML |
| `element.find("li")` | all elements with this name below it |
| `element.elements`, `element.descendants` | its children, and everything below |
| `element.textContent` | the text |
| `element.attribute("href")`, `element.style("width")`, `element.classNames` | what the component set |
| `element.property[T]("value")` | a property of the node, such as a field's value |
| `element.fireClick()`, `element.fire("submit")` | runs the listeners, and answers whether one prevented the default |
| `element.fire("keydown", event)` | the same, with an event of your own; `js.Dynamic.literal(key = "Escape")` is enough |

Pass an address to `new TestRoot(() => Some("/products"))` for components that read it.

## The model, without a component

State that lives in a class of its own needs no tree at all. That is the cheapest test there is, and a reason to write the
[state](state.md) down this way:

```scala src=guides/ui/src/test/scala/guides/ui/DemoSuite.scala#model-test
test("a basket adds up"):
  val basket = new Basket
  basket.add(Article("Tea", 349))
  basket.add(Article("Apple", 45))
  assertEquals(basket.label.get, "2 articles, 3.94 €")
  basket.cheapestFirst()
  assertEquals(basket.articles.snapshot.map(_.name), Vector("Apple", "Tea"))
```

## Time

`scala-ee-ui-testkit` has a clock the test moves. The tree's timers and futures run when the test says so:

```scala src=guides/ui/src/test/scala/guides/ui/ClockSuite.scala#clock
test("the stopwatch counts seconds, and stops with its component"):
  val clock       = new ManualDispatcher                    // the UI thread of this tree: it runs when told to
  val environment = new UiEnvironment(clock, (error, where) => fail(where, error))
  val root        = new TestRoot()
  var log         = Vector.empty[String]
  val stopwatch   = Runtime.mountRoot(new Stopwatch(line => log :+= line), root, environment)

  assert(root.html.contains("Running for 0 s"), root.html)
  clock.advance(3.seconds)
  assert(root.html.contains("Running for 3 s"), root.html)

  Runtime.unmount(stopwatch)
  assertEquals(clock.pending, 0)                            // nothing is left behind
  assertEquals(log, Vector("composed", "disposed"))
```

```scala src=guides/ui/src/test/scala/guides/ui/ClockSuite.scala#answer
test("an answer arrives when the test lets it"):
  val clock       = new ManualDispatcher
  val environment = new UiEnvironment(clock, (error, where) => fail(where, error))
  val root        = new TestRoot()
  val answer      = Promise[Int]()
  Runtime.mountRoot(new Stock(() => answer.future)(using environment.executionContext), root, environment)

  assert(!root.html.contains("in stock"), root.html)
  answer.success(3)
  clock.runPending()
  assert(root.html.contains("3 in stock"), root.html)
```

| Member of `ManualDispatcher` | Does |
|---|---|
| `advance(duration)` | moves the time, and runs what falls due, in order |
| `runPending()` | runs what waits for now, such as the continuation of a future |
| `pending` | how much is waiting: zero after `unmount`, or something was not closed |
| `uiThread = false` | lets code believe that it is on another thread, to test that it goes back |

The environment is also where a test gets hold of errors. Here the second argument fails the test; collect them instead when
an error is what the test expects.

## A form

```scala src=guides/ui/src/test/scala/guides/ui/UiSuite.scala#form-test
var signedUp = Option.empty[Account]
val account  = Account()
val root     = new TestRoot()
TestRender.mount(new SignUp(account, a => signedUp = Some(a)), root)
val form = root.element.find("form").head

form.fire("submit")                               // a blank name: not sent
assertEquals(signedUp, None)
assertEquals(root.element.find("p").map(_.textContent), Seq("must not be blank", ""))

account.name.set("Ada")                           // as typing into the field does
form.fire("submit")
assertEquals(signedUp, Some(account))
```

## A page as the server renders it

```scala src=guides/ui/src/test/scala/guides/ui/PageSuite.scala#render
/** What the server's handler does for an address: the HTML, and the status it belongs to. */
private def page(url: String): Future[(Int, String)] =
  val document = new ShopDocument(url, Products())
  UiServer
    .renderToStringAsync(UiServer.environment())(document)
    .map(html => (document.status, "<!doctype html>" + html))
```

This covers the routes, the loaders, the status and the head in one go. [The router's page](router.md#testing-routes) has the
tests that go with it.

## In a real browser

Nodes without a DOM cannot tell how wide something is, where the focus goes or whether hydration succeeds. Test those few
things with Playwright against the running application:

```js
test("a product goes into the cart", async ({ page }) => {
  const problems = []
  page.on("console", message => { if (message.type() === "error") problems.push(message.text()) })
  await page.goto("/products/42")
  await page.getByRole("button", { name: "Into the cart" }).click()
  await expect(page.getByRole("status")).toHaveText("1 article")
  expect(problems).toEqual([])                       // a failed hydration is an error in the console
})
```

Find elements by role and name, as a visitor does. A test that needs a class name to find a button has found a button without
a name.

<!-- pages: written by docsSync -->

---

[← Styles](styling.md) · [Contents](../../SUMMARY.md) · [Forms →](forms.md)
