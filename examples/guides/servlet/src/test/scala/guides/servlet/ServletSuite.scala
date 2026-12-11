package guides.servlet

import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}

import scala.concurrent.Await
import scala.concurrent.duration.*

import com.anjunar.scalaee.http.testing.TestRequest
import com.anjunar.scalaee.servlet.container.Servlets

// #testkit-imports
import com.anjunar.scalaee.servlet.testkit.ServletTestKit
// #testkit-imports

class ServletSuite extends munit.FunSuite:

  test("a servlet, found by discovery, in the test kit"):
    // #testkit
    val server   = ServletTestKit.deploy(Servlets.deployment.discover("guides.servlet"))
    val response = server.get("/hello?name=Ada") // no socket: the in-memory engine
    (response.status, response.text)             // (200, "Hello, Ada!")
    // #testkit
    assertEquals((response.status, response.text), (200, "Hello, Ada!"))
    assertEquals(server.get("/hello").text, "Hello, world!")

  test("a filter that authenticates"):
    val server = ServletTestKit.deploy(Main.deployment(Map("t0k3n" -> "ann")).setContextPath(""))
    // #filter-use
    server.get("/me").status                                   // 401
    server.get("/me", "Authorization" -> "Bearer t0k3n").text // "ann, reader: true"
    // #filter-use
    assertEquals(server.get("/me").status, 401)
    assertEquals(server.get("/me", "Authorization" -> "Bearer t0k3n").text, "ann, reader: true")

  test("an asynchronous servlet on the test kit's clock"):
    val server = ServletTestKit.deploy(Main.deployment(Map.empty).setContextPath(""))
    // #async-use
    val response = server.get("/later")
    response.complete // false: the request waits
    server.advance(1000)
    response.text     // "done"
    // #async-use
    assert(response.complete)
    assertEquals(response.text, "done")

  test("JSON in and out, and a body that is no JSON"):
    val server = ServletTestKit.deploy(Main.deployment(Map.empty).setContextPath(""))
    // #json-use
    server.post("/echo", """{"a":1}""", "application/json").text  // {"received":{"a":1}}
    server.post("/echo", """{"a":""", "application/json").status   // 400, a problem document
    // #json-use
    assertEquals(server.post("/echo", """{"a":1}""", "application/json").text, """{"received":{"a":1}}""")
    val broken = server.post("/echo", """{"a":""", "application/json")
    assertEquals(broken.status, 400)
    assertEquals(broken.header("Content-Type").map(_.takeWhile(_ != ';')), Some("application/problem+json"))

  test("a real server on a free port"):
    val running   = Main.server(0) // 0: a free port
    val listeners = Await.result(running.start(), 10.seconds)
    try
      val port   = listeners.head.address.port
      val client = HttpClient.newHttpClient()
      def get(path: String) =
        client.send(HttpRequest.newBuilder(URI.create(s"http://127.0.0.1:$port$path")).build(), HttpResponse.BodyHandlers.ofString())
      assertEquals(get("/health").body, "ok")
      assertEquals(get("/app/hello?name=Ada").body, "Hello, Ada!")
      assertEquals(get("/app/me").statusCode, 401)
    finally Await.result(running.stop(), 10.seconds)

  test("an access log"):
    val lines   = java.util.concurrent.ConcurrentLinkedQueue[String]()
    val running = Main.logged(Main.builder(0), line => { lines.add(line); () }).build()
    val port    = Await.result(running.start(), 10.seconds).head.address.port
    try
      val client = HttpClient.newHttpClient()
      client.send(HttpRequest.newBuilder(URI.create(s"http://127.0.0.1:$port/health")).build(), HttpResponse.BodyHandlers.ofString())
      val deadline = System.nanoTime() + 5_000_000_000L // the line is written when the exchange completes
      while lines.isEmpty && System.nanoTime() < deadline do Thread.sleep(10)
      assert(lines.stream().anyMatch(_.contains("\"GET /health HTTP/1.1\" 200")), lines.toString)
    finally Await.result(running.stop(), 10.seconds)

  test("requests as values"):
    val server = ServletTestKit.deploy(Servlets.deployment.discover("guides.servlet"))
    assertEquals(server.send(TestRequest("DELETE", "/hello")).status, 405)
