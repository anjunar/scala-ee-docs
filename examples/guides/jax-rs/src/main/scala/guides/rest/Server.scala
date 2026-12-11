package guides.rest

import scala.collection.mutable
import scala.concurrent.Future

import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.json.mapper.spi.AccessControl
import com.anjunar.scalaee.json.mapper.validation.*
import com.anjunar.scalaee.reflection.{Reflection, Type, TypeToken}
import com.anjunar.scalaee.rs.*
import com.anjunar.scalaee.rs.container.*
import com.anjunar.scalaee.rs.core.*
import com.anjunar.scalaee.rs.ext.*
import com.anjunar.scalaee.rs.json.ProblemDetails
import com.anjunar.scalaee.rs.json.mapper.{EntityLoader, JsonMapperFeature}
import com.anjunar.scalaee.rs.runtime.{RestApplication, RestApplicationBuilder}
import com.anjunar.scalaee.rs.validation.ValidationFeature
import com.anjunar.scalaee.validation.ValidatorFactory

// #store
object NoteStore:
  private val notes = mutable.LinkedHashMap.empty[String, Note]
  private var next  = 0

  def get(id: String): Option[Note] = synchronized(notes.get(id))
  def all: Vector[Note]             = synchronized(notes.values.toVector)
  def remove(id: String): Unit      = synchronized { notes.remove(id); () }
  def clear(): Unit                 = synchronized { notes.clear(); next = 0 }

  def add(note: Note): Note = synchronized {
    next += 1
    note.id.set(next.toString)
    note.version.set(1)
    notes(note.id.get) = note
    note
  }
// #store

// #resource
/** The server's side: implements the contract and carries no annotation of its own. */
class Notes extends NotesApi:
  def list(tag: Option[String], paging: Paging): Seq[Note] =
    NoteStore.all.filter(n => tag.forall(n.tags.snapshot.contains)).slice((paging.page - 1) * paging.size, paging.page * paging.size)

  def read(note: Note): Note = note

  def titled(title: String): Note = NoteStore.all.find(_.title.get == title).getOrElse(throw new NoteMissing(title))

  def create(note: Note): Note = NoteStore.add(note)

  def save(note: Note, body: Note): Future[Note] = // one object here: the loader keeps one per identity
    body.version.set(body.version.get + 1)
    Future.successful(body)

  def delete(note: Note): Unit = NoteStore.remove(note.id.get)
// #resource

// #loader
/** Loads an entity a path or query parameter names by its identity; none is 404. */
final class NoteLoader extends EntityLoader:
  private val noteClass                        = summon[TypeToken[Note]].tpe.classSymbol
  def handles(tpe: Type): Boolean              = tpe.classSymbol == noteClass
  def load(tpe: Type, id: String): Option[Any] = NoteStore.get(id)
  def id(entity: Any): String                  = entity.asInstanceOf[Note].id.get
// #loader

// #exception-mapper
final class NoteMissing(val title: String) extends RuntimeException(s"no note titled $title")

@Provider
final class NoteMissingMapper extends ExceptionMapper[NoteMissing]:
  def toResponse(e: NoteMissing): Response =
    new ProblemDetails(404, "/problems/note-missing", "No such note", Some(s"no note is titled '${e.title}'")).response
// #exception-mapper

// #authentication
/** Who is calling, from a header; a real application takes it from Scala EE Security. */
@Provider @com.anjunar.scalaee.annotation.Priority(Priorities.AUTHENTICATION)
final class HeaderAuthentication extends ContainerRequestFilter:
  def filter(request: ContainerRequestContext): Unit =
    request.getHeaderString("X-User").foreach { value =>
      val roles = value.dropWhile(_ != ';').drop(1).split(',').toSet
      request.securityContext = new SecurityContext:
        def userPrincipal: Option[UserPrincipal] = Some(new UserPrincipal { def name: String = value.takeWhile(_ != ';') })
        def isUserInRole(role: String): Boolean  = roles(role)
        def isSecure: Boolean                    = false
        def authenticationScheme: Option[String] = Some("header")
    }
// #authentication

// #policy
/** Puts a filter in front of every method that carries @AdminOnly, and of no other. */
@Provider
final class AdminPolicy extends DynamicFeature:
  def configure(resourceInfo: ResourceInfo, context: FeatureContext): Unit =
    if resourceInfo.resource.annotations.exists(_.instance.exists(_.isInstanceOf[AdminOnly])) then
      val _ = context.register(AdminFilter)

object AdminFilter extends ContainerRequestFilter:
  def filter(request: ContainerRequestContext): Unit =
    if !request.securityContext.isUserInRole("admin") then
      request.abortWith(new ProblemDetails(403, "/problems/forbidden", "Forbidden", Some("this needs an administrator")).response)
// #policy

object Application:
  // #mapper
  private val builder = JsonMapper.builder.access(AccessControl.permitAll).version[Note](_.version) // a stale save is 409
  val mapper: JsonMapper = builder.validation(ValidatorFactory.builder.forMapper(builder).build()).build()
  // #mapper

  // #application
  def builder(mapper: JsonMapper): RestApplicationBuilder =
    RestApplication.builder
      .path("api")
      .resources(Reflection.of[Notes])
      .providers(Reflection.of[NoteMissingMapper], Reflection.of[HeaderAuthentication], Reflection.of[AdminPolicy])
      .register(JsonMapperFeature(mapper).loader(new NoteLoader))          // objects as JSON, entities by identity
      .register(ValidationFeature(ValidatorFactory.default.validator))     // @Valid on bean parameters
  // #application
