package guides.services

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.rs.*
import com.anjunar.scalaee.validation.constraints.{NotBlank, Size}

// #contract
@reflect final class Task:
  val id                                   = Property("")
  @NotBlank @Size(max = 40) val title      = Property("")
  val done                                 = Property(false)

/** What the server implements and the browser calls. */
@Path("/tasks")
trait TasksApi:
  @GET @Produces("application/json")
  def list(): Seq[Task]

  @POST @Consumes("application/json") @Produces("application/json")
  def add(task: Task): Task

  @PUT @Path("/{id}") @Consumes("application/json") @Produces("application/json")
  def save(@PathParam id: String, task: Task): Task
// #contract
