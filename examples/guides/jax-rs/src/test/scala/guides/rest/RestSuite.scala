package guides.rest

import scala.concurrent.{Await, Future}
import scala.concurrent.duration.*

import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.rs.WebApplicationException

// #test-imports
import com.anjunar.scalaee.rs.client.{ClientRequestContext, ClientRequestFilter, DeferredCalls}
import com.anjunar.scalaee.rs.json.mapper.{JsonMapperFeature, MappedProblems}
import com.anjunar.scalaee.rs.testkit.{RestTestKit, RestTestServer}
// #test-imports
import com.anjunar.scalaee.rs.runtime.Links

class RestSuite extends munit.FunSuite:

  override def beforeEach(context: BeforeEach): Unit = NoteStore.clear()

  private def done[T](future: Future[T]): T = Await.result(future, 5.seconds)

  // #testkit
  val server: RestTestServer = RestTestKit.deploy(Application.builder(Application.mapper)) // no socket

  /** The contract, called as a browser calls it. A client's mapper declares no version. */
  def notes(filters: AnyRef*): DeferredCalls[NotesApi] =
    val client = filters.foldLeft(server.clientBuilder)(_.register(_)).register(JsonMapperFeature(JsonMapper.permitAll)).build()
    client.target(server.baseUri.toString).calls[NotesApi]
  // #testkit

  private def note(title: String, tags: String*): Note =
    val n = Note()
    n.title.set(title)
    n.tags.setAll(tags)
    n

  test("create, read, list"):
    // #calls
    val api     = notes()
    val created = done(api(_.create(note("First", "scala"))))     // POST /api/notes
    val read    = done(api(_.read(created)))                      // GET /api/notes/1: the note's identity is sent
    val page    = done(api(_.list(Some("scala"), Paging(1, 10)))) // GET /api/notes?tag=scala&page=1&size=10
    // #calls
    assertEquals((created.id.get, created.version.get), ("1", 1))
    assertEquals(read.title.get, "First")
    assertEquals(page.map(_.title.get), Seq("First"))
    assertEquals(page.head.tags.snapshot, Vector.empty[String]) // the summary view leaves the tags out

  test("raw requests through the test kit"):
    done(notes()(_.create(note("First"))))
    // #raw
    assertEquals(server.get("/api/notes/1").status, 200)
    assertEquals(server.get("/api/notes/7").status, 404)                    // no note to load
    assertEquals(server.get("/api/notes?size=100").status, 400)             // @Max(50) on the bean parameter
    val missing = server.get("/api/notes/titled/Nothing")
    assertEquals((missing.status, missing.header("Content-Type")), (404, Some("application/problem+json")))
    // #raw

  test("a save takes the whole object; a stale one is 409"):
    val api     = notes()
    val created = done(api(_.create(note("First"))))
    // #save
    val copy = done(api(_.read(created)))     // the client works on its own copy
    copy.title.set("First, edited")
    val saved = done(api(_.save(copy, copy))) // PUT /api/notes/1 with the whole note
    assertEquals((saved.title.get, saved.version.get), ("First, edited", 2))

    val stale = intercept[WebApplicationException](done(api(_.save(copy, copy)))) // copy still says version 1
    assertEquals(stale.response.status, 409)
    // #save

  test("validation problems come back by member"):
    // #problems
    val refused  = intercept[WebApplicationException](done(notes()(_.create(note("")))))
    val problems = MappedProblems.of(refused)
    assertEquals(refused.response.status, 400)
    assertEquals(problems.all.map(p => p.pathText -> p.code), Vector("/title" -> "constraint"))
    // #problems

  test("the admin filter guards delete"):
    // #client-filter
    /** Sends who is calling on every call of this client. */
    final class CallAs(user: String) extends ClientRequestFilter:
      def filter(context: ClientRequestContext): Unit = context.setHeader("X-User", user)

    val reader = notes(CallAs("bob;reader"))
    val admin  = notes(CallAs("ann;admin"))
    val first  = done(admin(_.create(note("First"))))
    assertEquals(intercept[WebApplicationException](done(reader(_.delete(first)))).response.status, 403)
    done(admin(_.delete(first))) // 204
    // #client-filter
    assertEquals(NoteStore.all, Vector.empty)

  test("typed links"):
    val first = done(notes()(_.create(note("First"))))
    // #links
    val application = Application.builder(Application.mapper).build()
    val read        = application.link(Links.to[Notes](_.read(first)))       // the note becomes its id
    val page        = application.link(Links.to[Notes](_.list(Some("scala"), Paging(2, 10))))
    assertEquals(read.toString, "GET /api/notes/1")
    assertEquals(page.href, "/api/notes?tag=scala&page=2&size=10")
    // #links

  test("served on a port"):
    // #serve-use
    val running = Main.start(0) // any free port
    try
      val client = java.net.http.HttpClient.newHttpClient()
      val get    = java.net.http.HttpRequest.newBuilder(running.baseUri.resolve("notes")).build()
      val answer = client.send(get, java.net.http.HttpResponse.BodyHandlers.ofString())
      assertEquals((answer.statusCode, answer.body), (200, "[]"))
    finally done(running.stop())
    // #serve-use
