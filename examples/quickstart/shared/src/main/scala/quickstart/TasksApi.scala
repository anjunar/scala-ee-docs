// #contract
package quickstart

import com.anjunar.scalaee.rs.*

import scala.concurrent.Future

/** The REST contract: the server's resource class implements it, the browser calls it. */
@Path("/tasks")
trait TasksApi:

  @GET
  @Produces("application/json")
  def list(): Future[Seq[Task]]

  @POST
  @Consumes("application/json")
  @Produces("application/json")
  def add(task: Task): Future[Task]
// #contract
