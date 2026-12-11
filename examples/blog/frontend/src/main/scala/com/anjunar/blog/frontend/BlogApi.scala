package com.anjunar.blog.frontend

import com.anjunar.blog.model.SessionState
import com.anjunar.blog.rest.*
import com.anjunar.scalaee.json.mapper.{BindingMode, JsonMapper}
import com.anjunar.scalaee.json.mapper.spi.AccessControl
import com.anjunar.scalaee.json.mapper.time.javaTime
import com.anjunar.scalaee.orm.json.OrmJson
import com.anjunar.scalaee.rs.WebApplicationException
import com.anjunar.scalaee.rs.client.{ClientBuilder, ClientRequestContext, ClientRequestFilter, DeferredCalls}
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import scala.concurrent.{ExecutionContext, Future}

/** The mapper of the browser and of the server's rendering: the model's annotated members, `java.time` as ISO text, and
  * the ORM's ids, references and versions as the server writes them. A client takes the versions from the answers
  * (`configureClient`), so that its next save names the version it read; a reference is read as a reference to its id
  * ([[ClientReferences]]).
  */
// #client-mapper
object BlogJsonClient:
  val mapper: JsonMapper =
    OrmJson.configureClient(JsonMapper.builder.access(AccessControl.permitAll).binding(BindingMode.Annotated).javaTime()).resolver(ClientReferences).build()
// #client-mapper

/** The blog's REST API from the browser: the traits the server implements (`com.anjunar.blog.rest`), called through
  * Scala EE JAX-RS's client, so that both sides read the same paths, parameters and types.
  *
  * @param origin the server's own address for a render on the server (`http://127.0.0.1:port`); in the browser the
  *   page's origin, so `None`.
  */
// #client
final class BlogApi(origin: Option[String])(using ExecutionContext):
  private var csrfToken = ""

  private val client = origin
    .fold(ClientBuilder.newBuilder)(value => ClientBuilder.newBuilder.register(new OriginFilter(value)))
    .register(JsonMapperFeature(BlogJsonClient.mapper))
    .register(new CsrfFilter(() => csrfToken))
    .build()

  private val service = client.target("/service")

  val posts: DeferredCalls[BlogPostsApi]                    = service.calls[BlogPostsApi]
  val auth: DeferredCalls[AuthApi]                          = service.calls[AuthApi]
  val editorial: DeferredCalls[EditorialPostsApi]           = service.calls[EditorialPostsApi]
  val translations: DeferredCalls[EditorialTranslationsApi] = service.calls[EditorialTranslationsApi]
  val tags: DeferredCalls[EditorialTagsApi]                 = service.calls[EditorialTagsApi]
  val authors: DeferredCalls[EditorialAuthorsApi]           = service.calls[EditorialAuthorsApi]
  val media: DeferredCalls[EditorialMediaApi]               = service.calls[EditorialMediaApi]
// #client

  /** Who is signed in, and the token the next changing call carries. */
  def session(): Future[SessionState] = auth(_.session()).map(remember)

  // #changing
  /** Keeps the token of an answer that carries a session: a login and a logout rotate it. */
  def remember(state: SessionState): SessionState =
    csrfToken = state.csrfToken
    state

  /** A changing call: the session's current token is asked for first, before every write, since a
    * session that expired in the meantime has a new one.
    */
  def changing[T](call: => Future[T]): Future[T] = session().flatMap(_ => call)
  // #changing

/** A render on the server calls its own server: relative paths go to its address. */
final class OriginFilter(origin: String) extends ClientRequestFilter:
  def filter(context: ClientRequestContext): Unit =
    if context.uri.startsWith("/") then context.uri = origin.stripSuffix("/") + context.uri

/** Every changing call carries the session's token (`X-CSRF-Token`), which the server compares with its own. */
final class CsrfFilter(token: () => String) extends ClientRequestFilter:
  def filter(context: ClientRequestContext): Unit =
    val safe = context.method == "GET" || context.method == "HEAD" || context.method == "OPTIONS"
    val value = token()
    if !safe && value.nonEmpty then context.setHeader("X-CSRF-Token", value)

/** A failure a page shows by its status: one the router or a page raises itself. */
final class HttpFailure(val status: Int) extends RuntimeException(s"HTTP $status")

object HttpFailure:
  /** The HTTP status of a failed call: the server's answer, or 503 where none came. */
  def status(error: Throwable): Int = error match
    case refused: WebApplicationException => refused.response.status
    case failure: HttpFailure             => failure.status
    case _                                => 503
