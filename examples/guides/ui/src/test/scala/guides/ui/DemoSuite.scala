package guides.ui

import com.anjunar.scalaee.ui.browser.testkit.{TestRender, TestRoot}
import com.anjunar.scalaee.ui.ssr.UiServer
import com.anjunar.scalaee.ui.viewport.Viewport.viewport
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.ElementComponent
import guides.ui.demo.*

/** The live examples of the pages: each renders on the server, and does what its page says. */
class DemoSuite extends munit.FunSuite:

  /** An example below a viewport, as the documentation's site shows it. */
  private final class Stage(make: () => AbstractComponent) extends ElementComponent:
    val tagName = "div"
    override def compose(): Unit = render(this) { viewport { child(make()) {} } }

  Demos.all.toSeq.sortBy(_._1).foreach { (name, make) =>
    test(s"$name renders on the server"):
      val html = UiServer.renderToString()(new Stage(make))
      assert(html.startsWith("<div"), html)
  }

  private def mounted(make: => AbstractComponent): TestRoot =
    val root = new TestRoot()
    TestRender.mount(new Stage(() => make), root)
    root

  private def press(root: TestRoot, label: String): Unit =
    root.element.find("button").find(_.textContent == label).getOrElse(fail(s"no button $label in ${root.html}")).fireClick()

  test("the counter derives its text"):
    val root = mounted(new CounterDemo)
    press(root, "+")
    assert(root.html.contains("1 is odd"), root.html)

  // #model-test
  test("a basket adds up"):
    val basket = new Basket
    basket.add(Article("Tea", 349))
    basket.add(Article("Apple", 45))
    assertEquals(basket.label.get, "2 articles, 3.94 €")
    basket.cheapestFirst()
    assertEquals(basket.articles.snapshot.map(_.name), Vector("Apple", "Tea"))
  // #model-test

  test("a card takes a title, a body and actions"):
    val root = mounted(new CardDemo)
    press(root, "Like")
    assertEquals(root.element.find("h4").map(_.textContent), Seq("A card with 1 likes"))

  test("a list keeps its rows' state"):
    val root = mounted(new ListDemo)
    press(root, "♥ 0")
    press(root, "First to the end")
    assertEquals(root.element.find("li").map(_.textContent), Seq("1. Grace ♥ 0Remove", "2. Barbara ♥ 0Remove", "3. Ada ♥ 1Remove"))

  test("keyed rows follow a replaced list"):
    val root = mounted(new KeyedDemo)
    press(root, "Measure again")
    assertEquals(root.element.find("li").map(_.textContent), Seq("rome: 24 %", "paris: 93 %", "berlin: 97 %"))

  test("dynamic builds the next step"):
    val root = mounted(new DynamicDemo)
    press(root, "To the payment")
    assertEquals(root.element.find("p").map(_.textContent), Seq("How is it paid?"))

  test("votes"):
    val root = mounted(new VotesDemo)
    press(root, "Scala")
    press(root, "Java")
    press(root, "Scala")
    assertEquals(root.element.find("li").map(_.textContent), Seq("Scala: 2", "Java: 1"))

  private def enter(root: TestRoot, name: String, value: String): Unit =
    val field = root.element.descendants.find(_.attribute("name").contains(name)).getOrElse(fail(s"no field $name"))
    field.setProperty("value", value)                 // what typing does, and its event
    field.fire("input")

  test("a profile is sent once it is valid"):
    val root = mounted(new ProfileDemo)
    root.element.find("form").head.fire("submit")
    assert(root.html.contains("Please correct"), root.html)
    assert(root.html.contains("must not be blank"), root.html)
    enter(root, "name", "Ada")
    enter(root, "email", "ada@example.org")
    enter(root, "age", "seventeen")
    assert(root.html.contains("Enter a whole number"), root.html)
    enter(root, "age", "17")
    root.element.find("form").head.fire("submit")
    assert(root.html.contains("Please correct"), root.html)
    enter(root, "age", "18")
    root.element.find("form").head.fire("submit")
    assert(root.html.contains("Sent: Ada, 18, de"), root.html)

  test("an order grows and shrinks by lines"):
    val root = mounted(new OrderDemo)
    press(root, "One more line")
    assert(root.html.contains("2 lines."), root.html)
    root.element.find("form").head.fire("submit")
    assert(root.html.contains("Something is missing."), root.html)
    press(root, "Remove")
    press(root, "Remove")
    root.element.find("form").head.fire("submit")
    assert(root.html.contains("must not be empty"), root.html)

  test("a price with a comma"):
    val root = mounted(new ConverterDemo)
    enter(root, "price", "3,5")
    assert(root.html.contains("the model holds Cents(350)"), root.html)
    enter(root, "price", "cheap")
    assert(root.html.contains("Enter an amount"), root.html)

  test("an owner is set by the model"):
    val root = mounted(new OwnerDemo)
    assert(root.html.contains("no owner"), root.html)
    press(root, "Grace")
    assert(root.html.contains("Grace Hopper, Compilers"), root.html)
    press(root, "Nobody")
    assert(root.html.contains("no owner"), root.html)

  test("tabs"):
    val root = mounted(new TabsDemo)
    press(root, "Messages (2)")
    press(root, "Read one")
    assert(root.html.contains("Messages (1)"), root.html)
    press(root, "Back to the overview")
    assert(root.html.contains("tab 0 is open"), root.html)
