package com.anjunar.blog.rest

import com.anjunar.blog.model.*
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.rs.*

import scala.concurrent.Future

// The blog's REST API: one trait per resource, implemented by the server's resource and called by the browser through
// Scala EE JAX-RS's client, so that both read the same paths, parameters and types. A change carries the whole object
// as read, with its version; the server answers with the object as saved and its links.

// #search
/** A post list's query. Every value is optional on the wire; the server checks them and answers
  * an unknown sort, a negative offset or a limit outside 1 to 100 with 400.
  */
@reflect
class PostSearch:
  @QueryParam("q") var query: Option[String]      = None
  @QueryParam("status") var status: Option[String] = None
  @QueryParam("sort") var sort: Option[String]     = None
  @QueryParam("offset") var offset: Option[String] = None
  @QueryParam("limit") var limit: Option[String]   = None
  @QueryParam("locale") var locale: Option[String] = None
// #search

object PostSearch:
  def apply(
      query: Option[String] = None,
      status: Option[String] = None,
      sort: Option[String] = None,
      offset: Option[Int] = None,
      limit: Option[Int] = None,
      locale: Option[String] = None
  ): PostSearch =
    val search = new PostSearch
    search.query = query.filter(_.nonEmpty)
    search.status = status.filter(_.nonEmpty)
    search.sort = sort.filter(_.nonEmpty)
    search.offset = offset.map(_.toString)
    search.limit = limit.map(_.toString)
    search.locale = locale.filter(_.nonEmpty)
    search

/** A catalogue's page: offset and limit. */
@reflect
class CatalogSearch:
  @QueryParam("offset") var offset: Option[String] = None
  @QueryParam("limit") var limit: Option[String]   = None

object CatalogSearch:
  def apply(offset: Int = 0, limit: Int = 20): CatalogSearch =
    val search = new CatalogSearch
    search.offset = Some(offset.toString)
    search.limit = Some(limit.toString)
    search

@Path("/health")
trait HealthApi:
  /** `UP` while the server answers. */
  @GET
  @Path("/live")
  @Produces("text/plain")
  def live(): Future[String]

  /** `UP` while the database answers too; 503 otherwise. */
  @GET
  @Path("/ready")
  @Produces("text/plain")
  def ready(): Future[String]

// #public
@Path("/blog/posts")
trait BlogPostsApi:
  @GET
  @Produces("application/json")
  def list(@BeanParam search: PostSearch): Future[Page[BlogPostSummary]]

  /** A published post, in German when asked for and published in German. */
  @GET
  @Path("/{slug}")
  @Produces("application/json")
  def read(@PathParam("slug") slug: String, @QueryParam("locale") locale: Option[String]): Future[BlogPost]
// #public

@Path("/auth")
trait AuthApi:
  @GET
  @Path("/session")
  @Produces("application/json")
  def session(): Future[SessionState]

  @GET
  @Path("/me")
  @Produces("application/json")
  def me(): Future[Account]

  @POST
  @Path("/login")
  @Consumes("application/json")
  @Produces("application/json")
  def login(body: LoginRequest): Future[SessionState]

  @POST
  @Path("/logout")
  @Produces("application/json")
  def logout(): Future[SessionState]

  /** Sends a confirmation link to a new address; `accepted` whether or not one was sent. */
  @POST
  @Path("/register")
  @Consumes("application/json")
  @Produces("application/json")
  def register(body: EmailRequest): Future[RecoveryResult]

  @POST
  @Path("/forgot-password")
  @Consumes("application/json")
  @Produces("application/json")
  def forgotPassword(body: EmailRequest): Future[RecoveryResult]

  /** Creates the account a registration link names, with the password chosen. */
  @POST
  @Path("/confirm")
  @Consumes("application/json")
  @Produces("application/json")
  def confirm(body: TokenPasswordRequest): Future[RecoveryResult]

  @POST
  @Path("/reset-password")
  @Consumes("application/json")
  @Produces("application/json")
  def resetPassword(body: TokenPasswordRequest): Future[RecoveryResult]

// #editorial
@Path("/editorial/posts")
trait EditorialPostsApi:
  @GET
  @Produces("application/json")
  def list(@BeanParam search: PostSearch): Future[Page[BlogPostSummary]]

  @POST
  @Consumes("application/json")
  @Produces("application/json")
  def create(body: BlogPost): Future[BlogPost]

  @GET
  @Path("/{id}")
  @Produces("application/json")
  def read(@PathParam("id") post: BlogPost): Future[BlogPost]

  @PUT
  @Path("/{id}")
  @Consumes("application/json")
  @Produces("application/json")
  def save(@PathParam("id") post: BlogPost, body: BlogPost): Future[BlogPost]

  @POST
  @Path("/{id}/publish")
  @Produces("application/json")
  def publish(@PathParam("id") post: BlogPost): Future[BlogPost]

  @POST
  @Path("/{id}/retract")
  @Produces("application/json")
  def retract(@PathParam("id") post: BlogPost): Future[BlogPost]
// #editorial

@Path("/editorial/posts/{postId}/translations")
trait EditorialTranslationsApi:
  /** The German translation, or 404 while there is none. */
  @GET
  @Path("/de")
  @Produces("application/json")
  def read(@PathParam("postId") post: BlogPost): Future[BlogPostTranslation]

  @POST
  @Path("/de")
  @Consumes("application/json")
  @Produces("application/json")
  def create(@PathParam("postId") post: BlogPost, body: BlogPostTranslation): Future[BlogPostTranslation]

  @PUT
  @Path("/{id}")
  @Consumes("application/json")
  @Produces("application/json")
  def save(
      @PathParam("postId") post: BlogPost,
      @PathParam("id") translation: BlogPostTranslation,
      body: BlogPostTranslation
  ): Future[BlogPostTranslation]

  @POST
  @Path("/{id}/publish")
  @Produces("application/json")
  def publish(
      @PathParam("postId") post: BlogPost,
      @PathParam("id") translation: BlogPostTranslation
  ): Future[BlogPostTranslation]

  @POST
  @Path("/{id}/retract")
  @Produces("application/json")
  def retract(
      @PathParam("postId") post: BlogPost,
      @PathParam("id") translation: BlogPostTranslation
  ): Future[BlogPostTranslation]

@Path("/editorial/tags")
trait EditorialTagsApi:
  @GET
  @Produces("application/json")
  def list(@BeanParam search: CatalogSearch): Future[Page[BlogTag]]

  @POST
  @Consumes("application/json")
  @Produces("application/json")
  def create(body: BlogTag): Future[BlogTag]

  @PUT
  @Path("/{id}")
  @Consumes("application/json")
  @Produces("application/json")
  def save(@PathParam("id") tag: BlogTag, body: BlogTag): Future[BlogTag]

@Path("/editorial/authors")
trait EditorialAuthorsApi:
  /** The accounts a post can name as its author: administrators that are not locked. */
  @GET
  @Produces("application/json")
  def list(@BeanParam search: CatalogSearch): Future[Page[Account]]

  /** Changes an author's display name; nothing else of an account is written from a document. */
  @PUT
  @Path("/{id}")
  @Consumes("application/json")
  @Produces("application/json")
  def save(@PathParam("id") account: Account, body: Account): Future[Account]

@Path("/editorial/media")
trait EditorialMediaApi:
  /** Stores a JPEG or PNG image of at most 5 MiB and 4096 by 4096 pixels; the name is the file's. */
  @POST
  @Consumes("image/jpeg", "image/png")
  @Produces("application/json")
  def upload(
      @HeaderParam("Content-Type") contentType: String,
      @QueryParam("name") name: Option[String],
      body: Array[Byte]
  ): Future[MediaSummary]
