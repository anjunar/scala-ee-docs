package next

import java.nio.file.Files as Disk
import java.util.concurrent.{LinkedBlockingQueue, TimeUnit}

import scala.concurrent.{Await, ExecutionContext, Future}
import scala.concurrent.duration.*

import com.anjunar.scalaee.http.HttpServer
import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.orm.{Database, Session}
import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.rs.runtime.RestApplication
import com.anjunar.scalaee.rs.servlet.SeBootstrap
import com.anjunar.scalaee.servlet.container.{DeploymentInfo, Servlets}
import com.anjunar.scalaee.ui.ssr.UiServer
import com.anjunar.scalaee.websocket.container.WebSocketDeploymentInfo

class NextSuite extends munit.FunSuite:
  given ExecutionContext = ExecutionContext.global

  private def done[T](future: Future[T]): T = Await.result(future, 15.seconds)

  private def until(what: String)(condition: => Boolean): Unit =
    val end = System.nanoTime() + 10.seconds.toNanos
    while !condition && System.nanoTime() < end do Thread.sleep(5)
    assert(condition, what)

  private val database = FunFixture[Database](
    setup = _ => Data.open(Disk.createTempDirectory("next").resolve("tasks.db")),
    teardown = _.source.close()
  )

  private def serving[R](info: DeploymentInfo)(body: Int => R): R =
    val manager = Servlets.newContainer().addDeployment(info)
    manager.deploy()
    val server = HttpServer.builder.addHttpListener(0, "127.0.0.1").setHandler(manager.start()).build()
    val port   = done(server.start()).head.address.port
    try body(port)
    finally done(server.stop())

  private def save(database: Database, title: String): Task =
    val task = Task(title)
    database.session(Session.current.save(task))
    task

  database.test("a live query runs again after a commit"): database =>
    val seen = LinkedBlockingQueue[Seq[String]]()
    val open = LiveQueries(database).titles(seen.add(_): Unit)
    assertEquals(seen.poll(10, TimeUnit.SECONDS), Seq.empty)
    save(database, "Tea")
    assertEquals(seen.poll(10, TimeUnit.SECONDS), Seq("Tea"))
    open.close()

  test("a contract's stream of events reaches its client"):
    val application = RestApplication.builder.path("api").resources(Reflection.of[NoticesResource]).register(JsonMapperFeature(JsonMapper.permitAll)).build()
    val running     = done(SeBootstrap.start(application, SeBootstrap.Configuration(port = 0)))
    try
      val notices = NoticesClient.api(running.baseUri.toString)
      val status  = Property("")
      val list    = ListProperty[String]()
      val simple  = ListProperty[String]()
      val open    = NoticesClient.watch(notices, list, status)
      val other   = NoticesClient.follow(notices, simple)
      until("open")(status.get == "live")
      until("both")({ Notices.publish(Notice("1", "Tea is ready")); simple.asSeq.nonEmpty && list.asSeq.nonEmpty })
      assertEquals(list.asSeq.head, "Tea is ready")
      open.close()
      other.close()
    finally done(running.stop())

  test("a model follows the server's"):
    val info = Servlets.deployment
    WebSocketDeploymentInfo().addEndpoint(Reflection.of[BoardsEndpoint]).install(info)
    serving(info): port =>
      val board = new Board
      val open  = LivePage.follow(s"ws://127.0.0.1:$port/live", board)
      LiveBoards.rename("Today")
      until("the title")(board.title.get == "Today")
      open.close()

  database.test("a board fed by the database"): database =>
    val source = LiveBoards.ofDatabase(database)
    assertEquals(source.followers, 0)

  test("links are calls, and the contract writes their addresses"):
    val id = java.util.UUID.fromString("00000000-0000-0000-0000-000000000007")
    assertEquals(Pages(_.task(id)).url, "/tasks/00000000-0000-0000-0000-000000000007")
    assertEquals(Pages(_.tasks(Filter("tea", 2))).url, "/?q=tea&page=2")
    assertEquals(Pages(_.tasks()).url, "/")

  test("the editor names its member"):
    val html = done(UiServer.renderToStringAsync()(new PostForm(new Post)))
    assert(html.contains("name=\"body\""), html)
    assert(html.contains("Write **here**.</textarea>"), html)

  test("keys are declared where their handler is"):
    assert(done(UiServer.renderToStringAsync()(new Keys)).startsWith("<div>"))

  database.test("the JVM renders a page"): database =>
    val task  = save(database, "Tea")
    val store = DatabaseStore(database)
    assert(done(Rendered.html("/", store)).contains(s"""href="/tasks/${task.id.get}""""))
    assert(done(Rendered.html(s"/tasks/${task.id.get}", store)).contains("<h1>Tea</h1>"))
    assert(done(Rendered.html("/nowhere", store)).contains("There is no such page"))

  database.test("a table over the database"): database =>
    val environment        = UiServer.environment()
    given ExecutionContext = environment.executionContext
    val html = done(UiServer.renderToStringAsync(environment)(new TaskTable(database, ExecutionContext.global)))
    assert(html.contains("role=\"grid\"") && html.contains("Title"), html)
