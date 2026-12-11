package guides.rest

import scala.concurrent.Future

import com.anjunar.scalaee.json.mapper.View
import com.anjunar.scalaee.json.mapper.annotation.JsonId
import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.validation.Valid
import com.anjunar.scalaee.validation.constraints.{Max, Min, NotBlank, Size}

// #imports
import com.anjunar.scalaee.rs.*
import com.anjunar.scalaee.rs.core.MediaType
import com.anjunar.scalaee.rs.json.mapper.{UseView, ViewOf}
// #imports

// #model
final class Note:
  @JsonId val id                      = Property("") // assigned by the server
  @NotBlank @Size(max = 80) val title = Property("")
  val text                            = Property("")
  val tags                            = ListProperty[String]()
  val version                         = Property(0)

/** Views live in objects of their own: an annotation names them. */
object Full extends ViewOf[Note]:
  val view = View[Note](_.id, _.title, _.text, _.tags, _.version)

object Summary extends ViewOf[Note]:
  val view = View[Note](_.id, _.title)

object NewNote extends ViewOf[Note]:
  val view = View[Note](_.title, _.text, _.tags)
// #model

// #paging
/** A bean parameter: bound through its constructor, validated with @Valid. */
final class Paging(
    @QueryParam("page") @DefaultValue("1") @Min(1) val page: Int,
    @QueryParam("size") @DefaultValue("20") @Max(50) val size: Int
)
// #paging

// #admin
/** A policy annotation of the application's own: see the filter that enforces it. */
@reflect final class AdminOnly extends scala.annotation.StaticAnnotation
// #admin

// #contract
/** The REST contract: the server's resource class implements it, a client calls it. */
@Path("/notes") @Produces(MediaType.APPLICATION_JSON)
trait NotesApi:
  @GET @UseView(Summary)
  def list(@QueryParam("tag") tag: Option[String], @Valid @BeanParam paging: Paging): Seq[Note]

  @GET @Path("/{id}") @UseView(Full)
  def read(@PathParam("id") note: Note): Note // the server loads it; a client sends its identity

  @GET @Path("/titled/{title}") @UseView(Full)
  def titled(@PathParam("title") title: String): Note

  @POST @Consumes(MediaType.APPLICATION_JSON) @UseView(Full)
  def create(@UseView(NewNote) note: Note): Note // a body without a path parameter of its type: read new

  @PUT @Path("/{id}") @Consumes(MediaType.APPLICATION_JSON) @UseView(Full)
  def save(@PathParam("id") note: Note, body: Note): Future[Note] // the stored note, the document applied

  @DELETE @Path("/{id}") @AdminOnly
  def delete(@PathParam("id") note: Note): Unit // 204
// #contract
