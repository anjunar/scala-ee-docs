package guides.ui

import com.anjunar.scalaee.property.ListProperty

// #test-imports
import com.anjunar.scalaee.ui.browser.testkit.{TestRender, TestRoot}
// #test-imports

class UiSuite extends munit.FunSuite:

  test("the counter counts"):
    // #test
    val root = new TestRoot()                         // nodes without a DOM, which record what is written to them
    TestRender.mount(new Counter, root)
    val increment = root.element.find("button").head
    assertEquals(increment.textContent, "Increment")
    increment.fireClick()
    assert(root.html.contains("Count: 1"), root.html)
    // #test

  test("statements follow the list"):
    val items = ListProperty[String]()
    val root  = new TestRoot()
    TestRender.mount(new Shopping(items), root)
    assert(root.html.contains("Nothing to buy."), root.html)
    items.add("Tea")
    items.add("Milk")
    assertEquals(root.element.find("li").map(_.textContent), Seq("Tea", "Milk"))
    assert(!root.html.contains("Nothing to buy."), root.html)

  test("context"):
    val root = new TestRoot()
    TestRender.mount(new Shell("Ada"), root)
    assertEquals(root.element.find("p").head.textContent, "Hello, Ada")

  test("a form checks its model"):
    // #form-test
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
    // #form-test

  test("rendered on the server"):
    // #server-test
    val html = Main.html()
    assert(html.contains("Count: 0") && html.contains("<button"), html)
    // #server-test
