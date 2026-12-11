package guides.cdi

import scala.concurrent.{Await, ExecutionContext, Future}
import scala.concurrent.duration.*

import com.anjunar.scalaee.cdi.context.Contexts
import com.anjunar.scalaee.cdi.inject.Named
// #testkit-imports
import com.anjunar.scalaee.cdi.testkit.CdiTestKit
import com.anjunar.scalaee.reflection.Reflection
// #testkit-imports

class CdiSuite extends munit.FunSuite:

  // The application's beans. (With the test kit on the class path, discovery would also find the kit's own
  // extension, which it cannot instantiate: CdiTestKit.performDefaultDiscovery fails with C191, so the tests name them.)
  private val application = Seq(
    Reflection.of[FriendlyGreeting], Reflection.of[Settings.type], Reflection.of[Greeter], Reflection.of[FormalGreeting],
    Reflection.of[Reception], Reflection.of[Orders], Reflection.of[Mailer], Reflection.of[TimingInterceptor],
    Reflection.of[CallLog], Reflection.of[Reports], Reflection.of[Cache], Reflection.of[Greetings], Reflection.of[Warmup]
  )

  private def withContainer[T](body: com.anjunar.scalaee.cdi.se.SeContainer => T): T =
    CdiTestKit.of(application*).run(test => body(test.container))

  test("the deployment starts and greets"):
    withContainer { container =>
      assertEquals(container.select[Greeter].get.greet(), "Hello, Scala EE!")
      assertEquals(container.select[Reception].get.welcome("Ann"), "Good day, Ann.")
      assertEquals(container.select[Greetings].get.every("Bo"), Seq("Good day, Bo.", "Hello, Bo!"))
      assert(container.select[Warmup].get.started)
      assertEquals(container.select[Cache].get.get("greeting"), Some("Hello"))
    }

  test("an event reaches its observers"):
    withContainer { container =>
      // #fire
      container.select[Orders].get.place(42)
      container.select[Mailer].get.confirmed // ArrayBuffer(42)
      // #fire
      assertEquals(container.select[Mailer].get.confirmed.toList, List(42L))
    }

  test("an interceptor around a business method"):
    withContainer { container =>
      container.select[Reports].get.monthly()
      assertEquals(container.select[CallLog].get.calls.toList, List("monthly"))
    }

  test("a request-scoped connection, disposed at the end of the request"):
    // #request
    val result = CdiTestKit
      .of(Reflection.of[Connections])
      .run { container =>
        val answer = container.inRequest(container.select[Connection].get.query("select 1"))
        (answer, container.select[Connections].get.closed.toList)
      }
    // result: (List("db://orders: select 1"), List("closed")): the request ended, the disposer ran
    // #request
    assertEquals(result, (List("db://orders: select 1"), List("closed")))

  test("a test container with a mock"):
    // #mock
    val text = CdiTestKit
      .of(Reflection.of[Greeter], Reflection.of[FriendlyGreeting])
      .mock[String]("tests", Named("audience")) // replaces the producer of Settings
      .run(container => container.select[Greeter].get.greet())
    // text: "Hello, tests!"
    // #mock
    assertEquals(text, "Hello, tests!")

  test("the request's contexts in a Future"):
    given ExecutionContext = ExecutionContext.global
    val answer = CdiTestKit.of(Reflection.of[Connections]).run { container =>
      container.inRequest {
        val connection = container.select[Connection].get
        // #propagate
        val request = Contexts.snapshot() // the contexts active here, in the request
        val rows    = Future(request.run(connection.query("select 2"))) // the task runs in them
        // #propagate
        Await.result(rows, 5.seconds)
      }
    }
    assertEquals(answer, Seq("db://orders: select 2"))
