# 3. The REST contracts

The blog's API is a set of Scala traits in the model, one per resource. The server implements each trait; the browser
calls the same trait through JAX-RS's client. Both read one set of paths, parameters and types, so the compiler
catches a change that one side has not followed.

## The contracts

The public posts:

```scala src=blog/model/src/main/scala/com/anjunar/blog/rest/Contracts.scala#public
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
```

A list's parameters are a bean, read from the query string:

```scala src=blog/model/src/main/scala/com/anjunar/blog/rest/Contracts.scala#search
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
```

Every value is an `Option[String]`, so that a wrong value is the resource's to answer with a clear message (400), not
a failed conversion. The editors' posts:

```scala src=blog/model/src/main/scala/com/anjunar/blog/rest/Contracts.scala#editorial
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
```

* `@PathParam("id") post: BlogPost`: a path names an entity, and the server loads it from the request's session by its
  id before the method runs. A post that does not exist is a 404 the method never sees.
* `save(post, body)` receives the stored post with the document applied to it, as the server's mapper allows; `post`
  and `body` are the same object. The document's version is checked against the stored one first (chapter 4).
* Every method answers a `Future`. On the server a resource answers at once, `Future.successful(...)`; in the browser
  the call completes when the answer arrives.

## The application

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/Rest.scala#application
/** The REST API under `/service`. */
@ApplicationPath("service")
class ServerApplication extends Application
```

The API lives under `/service`. Resources and providers are CDI beans that JAX-RS's CDI integration finds; nothing is
listed by hand.

## A resource

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/resources/EditorialResources.scala#posts-resource
/** The editors' posts: drafts and published posts, with the actions the state allows. */
class EditorialPostsResource @Inject() (current: CurrentSession, caller: Caller, lifecycle: MediaLifecycle)
    extends EditorialPostsApi:

  override def list(search: PostSearch): Future[Page[BlogPostSummary]] =
    given Session = current.get
    caller.requireAdmin()
    val query        = PostQuery.parse(search, editorial = true)
    val (rows, total) = query.run
    rows.foreach(row => row.links = PostViews.summaryLinks(row, editorial = true, editor = true, BlogPost.DefaultLocale))
    val page = Page(rows, total)
    page.links = PostViews.pageLinks(query, total, editorial = true)
    Future.successful(page)

  override def create(body: BlogPost): Future[BlogPost] =
    given session: Session = current.get
    caller.requireAdmin()
    if session.find[BlogPost](body.id.get).isDefined then throw new BadRequestException()
    PostRules.check(body, lifecycle)
    session.save(body)
    Future.successful(result(body))

  override def read(post: BlogPost): Future[BlogPost] =
    given Session = current.get
    caller.requireAdmin()
    Future.successful(result(post))

  override def save(post: BlogPost, body: BlogPost): Future[BlogPost] =
    given session: Session = current.get
    caller.requireAdmin()
    PostRules.check(post, lifecycle)
    session.save(post)
    Future.successful(result(post))
```

* The resource is a CDI bean with constructor injection: the request's session (`CurrentSession`), the caller
  (chapter 5) and a service for images.
* `given Session = current.get` makes the request's session the one the ORM's calls use.
* `caller.requireAdmin()` answers 401 without a session and 403 for a reader (chapter 6).
* `PostRules.check` checks what constraints on members cannot: a slug no other post uses, a cover image with
  alternative text, references that name existing roots.
* `result` adds what the answer shows beyond the stored post, and its links.

Publishing is a command of its own, which locks the row while it decides:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/resources/EditorialResources.scala#publish
override def publish(post: BlogPost): Future[BlogPost] =
  given session: Session = current.get
  caller.requireAdmin()
  val locked = session.find[BlogPost](post.id.get, LockWait.Wait).getOrElse(throw new NotFoundException())
  if locked.published || !PostDocument.hasContent(locked.content.get, locked.contentFormat.get) then
    ApiProblems.conflict("Only a draft with content can be published.")
  locked.status.set(BlogPostStatus.PUBLISHED)
  locked.publishedAt.set(Some(Instant.now()))
  session.save(locked)
  Future.successful(result(locked))
```

`find(id, LockWait.Wait)` loads the post and locks its row until the transaction ends, waiting for another
transaction that holds it, so two editors who publish at the same moment do not both succeed.

## The client

The browser builds one client and takes a set of calls per contract:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/BlogApi.scala#client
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
```

`api.editorial(_.save(body, body))` is a call of the trait's method, sent as `PUT /service/editorial/posts/{id}`
with the post as JSON, and answered as a `Future[BlogPost]`. The filters add what every call needs: the CSRF token on
changing calls (chapter 6), and on the server's own render the server's address (chapter 8).

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/BlogApi.scala#changing
/** Keeps the token of an answer that carries a session: a login and a logout rotate it. */
def remember(state: SessionState): SessionState =
  csrfToken = state.csrfToken
  state

/** A changing call: the session's current token is asked for first, before every write, since a
  * session that expired in the meantime has a new one.
  */
def changing[T](call: => Future[T]): Future[T] = session().flatMap(_ => call)
```

Next: [4. JSON](json.md).

<!-- pages: written by docsSync -->

---

[← 2. The database](database.md) · [Contents](../SUMMARY.md) · [4. JSON →](json.md)
