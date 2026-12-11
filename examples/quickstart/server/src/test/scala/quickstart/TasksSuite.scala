package quickstart

import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}
import com.anjunar.scalaee.cdi.se.SeContainerInitializer
import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.rs.BadRequestException
import com.anjunar.scalaee.rs.cdi.RestCdi
import com.anjunar.scalaee.rs.client.DeferredCalls
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.rs.testkit.RestTestKit
import com.anjunar.scalaee.servlet.cdi.ServerStartup

import scala.concurrent.Await
import scala.concurrent.duration.*

// #test
/** In tests no server starts: the application is called in the same process. */
@Singleton
class NoServer:
  @Produces
  def startup: ServerStartup = ServerStartup.Disabled

class TasksSuite extends munit.FunSuite:

  /** The contract, called as the browser calls it, against the application CDI assembled. */
  private def withTasks[T](body: DeferredCalls[TasksApi] => T): T =
    val container = SeContainerInitializer().initialize()
    try
      val rest   = RestCdi(container)
      val server = RestTestKit.serve(rest.application, rest.turns)
      val client = server.clientBuilder.register(JsonMapperFeature(JsonMapper.permitAll)).build()
      body(client.target(server.baseUri.toString).calls[TasksApi])
    finally container.close()

  test("a task that was added is listed"):
    withTasks { tasks =>
      val task = new Task
      task.title.set("Test the contract")
      Await.result(tasks(_.add(task)), 5.seconds)
      val listed = Await.result(tasks(_.list()), 5.seconds)
      assertEquals(listed.map(_.title.get), Seq("Test the contract"))
    }

  test("a blank title is refused"):
    withTasks { tasks =>
      intercept[BadRequestException](Await.result(tasks(_.add(new Task)), 5.seconds))
    }
// #test
