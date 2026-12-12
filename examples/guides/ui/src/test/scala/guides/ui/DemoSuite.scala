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
