package guides.services

import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.json.Json
import com.anjunar.scalaee.rs.WebApplicationException
import com.anjunar.scalaee.rs.json.ProblemDetails
import com.anjunar.scalaee.rs.model.ResourceMethod
import com.anjunar.scalaee.rs.runtime.RestApplication
import com.anjunar.scalaee.rs.runtime.spi.{InstanceFactory, Lease}
import com.anjunar.scalaee.ui.cdi.RootScope
import com.anjunar.scalaee.ui.rest.RenderRequestState
// #test-imports
import com.anjunar.scalaee.cdi.testkit.CdiTestKit
import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.rs.client.DeferredCalls
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.rs.testkit.RestTestKit
import com.anjunar.scalaee.ui.browser.testkit.{TestRender, TestRoot}
import com.anjunar.scalaee.ui.cdi.Cdi
// #test-imports

import scala.concurrent.{Future, Promise}
import scala.scalajs.js.timers.setTimeout

/** The server of these tests: the contract, implemented as any resource class. */
final class MemoryTasks extends TasksApi:
  private var tasks = Vector(task("1", "Read the draft"))

  private def task(id: String, title: String): Task =
    val made = new Task
    made.id.set(id)
    made.title.set(title)
    made

  def list(): Seq[Task] = tasks

  def add(sent: Task): Task =
    if tasks.exists(_.title.get == sent.title.get) then
      val taken = Json.Obj(
        "path"    -> Json.Arr(Vector(Json.Str("title"))),
        "message" -> Json.Str("is on the list already")
      )
      throw new WebApplicationException(
        new ProblemDetails(422, title = "Not added", errors = Some(Json.Arr(Vector(taken)))).response
      )
    val added = task((tasks.size + 1).toString, sent.title.get)
    tasks = tasks :+ added
    added

  def save(id: String, sent: Task): Task =
    if sent.done.get && id == "1" then throw new WebApplicationException(403)
    sent

class ServicesSuite extends munit.FunSuite:
  private given scala.concurrent.ExecutionContext = munitExecutionContext

  private def settled(): Future[Unit] =
    val done = Promise[Unit]()
    setTimeout(20)(done.success(()))
    done.future

  private val one = new InstanceFactory:
    private val tasks = new MemoryTasks
    override def lease(method: ResourceMethod): Lease = new Lease:
      def instance: Any   = tasks
      def release(): Unit = ()

  private def titles(root: TestRoot) = root.element.find("li").map(_.textContent.stripSuffix("Done"))

  // #page-test
  /** The page over a server in memory: the calls run, without a network. */
  private def page(): TestRoot =
    val server = RestTestKit.deploy(
      RestApplication.builder
        .resources(Reflection.of[MemoryTasks])
        .register(JsonMapperFeature(JsonMapper.permitAll))
        .instances(one)
    )
    val calls = server.clientBuilder
      .register(JsonMapperFeature(JsonMapper.permitAll))
      .build()
      .target(server.baseUri.toString)
      .calls[TasksApi]
    val beans = CdiTestKit.of().mock[DeferredCalls[TasksApi]](calls).start()

    val root = new TestRoot()
    val page = new TasksPage
    Cdi.provide(beans.container)(using page)             // what inject[T] finds
    TestRender.mount(page, root)
    root
  // #page-test

  test("the page shows what the server has, and adds to it"):
    val root = page()
    for
      _    <- settled()
      _     = assertEquals(titles(root), Seq("Read the draft"))
      input = root.element.find("input").head
      _     = input.setProperty("value", "Write the report")
      _     = input.fire("input")
      _     = root.element.find("form").head.fire("submit")
      _    <- settled()
    yield assertEquals(titles(root), Seq("Read the draft", "Write the report"))

  test("a refusal stands at its field"):
    val root = page()
    for
      _    <- settled()
      input = root.element.find("input").head
      _     = input.setProperty("value", "Read the draft")
      _     = input.fire("input")
      _     = root.element.find("form").head.fire("submit")
      _    <- settled()
    yield assert(root.html.contains("is on the list already"), root.html)

  test("a change that was refused is taken back"):
    val root = page()
    for
      _ <- settled()
      _  = root.element.find("button").find(_.textContent == "Done").get.fireClick()
      _  = assert(root.html.contains("Open again"), root.html)
      _ <- settled()
    yield
      assert(root.html.contains("Not saved"), root.html)
      assert(!root.html.contains("Open again"), root.html)

  test("a page injects its beans"):
    // #test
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
    // #test

  test("each render has a request of its own"):
    val beans = CdiTestKit
      .of(Reflection.of[BasketState], Reflection.of[Shop], Reflection.of[RenderRequestState])
      .start()
    val renders = new Renders(beans.container)
    def full    = new BasketCount
    for
      first  <- renders.render("http://localhost", Nil) { beans.select[Basket].get.add("Tea"); full }
      second <- renders.render("http://localhost", Nil)(full)
    yield
      assert(first.contains("1 in the basket"), first)
      assert(second.contains("0 in the basket"), second)
