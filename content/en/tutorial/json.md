# 4. JSON

Every payload crosses the wire through Scala EE JSON Mapper. Both server and browser bind the same domain classes,
tailoring only where their roles diverge — server-only read-only fields, database entity resolution, and optimistic
version checks on the server versus lightweight reference decoding on the client.

## The server's mapper

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/Rest.scala#mapper
object BlogJson:
  val inputRules: InputRules = InputRules.strict.copy(notAccepted = false, readOnly = false)

  def configure(builder: JsonMapper.Builder): JsonMapper.Builder =
    OrmJson.configure(
      ReadOnlyMembers.configure(builder.binding(BindingMode.Annotated).javaTime().bind[Linked](_.ignoreOnInput(_.links)))
    )

@Singleton
class BlogJsonCustomizer extends JsonMapperCustomizer:
  override def customize(builder: JsonMapper.Builder): Unit =
    BlogJson.configure(builder)
    ()
```

* `BindingMode.Annotated`: only members with `@JsonProperty` are bound (chapter 1).
* `javaTime()` writes `Instant` and the other `java.time` types as ISO text.
* `bind[Linked](_.ignoreOnInput(_.links))`: the links of an answer are written, never read from a request.
* `OrmJson.configure` teaches the mapper the ORM's ids, versions and references: a `Ref` is `{"id": …}`.
* The input rules are strict: a member the class does not have, or a value of the wrong type, is answered with 400
  and its path. Members the server does not take from a request (below) and read-only ones are skipped without a
  problem, because the browser sends back the whole post it read.
* `JsonMapperCustomizer` is how a CDI application shapes the mapper the CDI integration builds.

## What a request may not set

Some members go out in every answer but must never come back in: what the server decides itself (a post's status and
dates) and what it adds to an answer (summaries, languages). The model cannot say so with an annotation, because the
browser reads the same classes from the server's answers and has to read these members there. So the server's mapper
adds the rules:

```scala src=blog/model/src/main/scala/com/anjunar/blog/model/ReadOnlyMembers.scala#read-only
object ReadOnlyMembers:

  def configure(builder: JsonMapper.Builder): JsonMapper.Builder =
    builder
      .bind[BlogPost](
        _.ignoreOnInput(
          _.status,
          _.publishedAt,
          _.updatedAt,
          _.contentLocale,
          _.availableLocales,
          _.writer,
          _.tagSummaries,
          _.cover
        )
      )
      .bind[BlogPostTranslation](_.ignoreOnInput(_.locale, _.published))
      .bind[Account](_.ignoreOnInput(_.email, _.role))
      .bind[Media](_.ignoreOnInput(_.name, _.contentType, _.width, _.height, _.byteSize, _.createdAt))
```

A request that sends a post's `status` changes nothing: the member is ignored on input. Publishing is its own command
(chapter 3), with its own checks.

## References and entities in paths

A post's document names its author and its tags by id. The resolver looks each one up in the request's session:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/Rest.scala#resolver
/** References in a document are looked up in the request's session; a document never creates a root. */
object BlogResolverPolicy extends ResolverPolicy:
  private val root = Reflection.of[Root]
  override def mayCreate(request: ReferenceRequest): Boolean =
    (request.owner.nonEmpty || request.property.nonEmpty) && !request.actual.isSubclassOf(root)

@Singleton
class JsonProducers:
  /** Who may read and write which member is the model's annotations and the resources' checks, not a policy. */
  @Produces
  @ApplicationScoped
  def access(): AccessControl = AccessControl.permitAll

  @Produces
  @RequestScoped
  @Typed(classOf[EntityResolver])
  def resolver(current: CurrentSession): EntityResolver = new SessionResolver(current.get, BlogResolverPolicy)
```

`mayCreate` refuses to create a root from a document: a post can only name tags that exist. `AccessControl.permitAll`
says that this blog decides who may read and write a member by the model's annotations and the resources' checks, not
by a policy (chapter 6).

The mapper joins JAX-RS through a feature, which also loads the entities a path names and checks versions:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/Rest.scala#feature
/** The JSON mapper in JAX-RS: entities in paths loaded from the request's session, a change checked against the
  * version it was read at (409 for a stale one).
  */
@Provider
class BlogJsonFeature @Inject() (mapper: JsonMapper, current: CurrentSession) extends Feature:
  override def configure(context: FeatureContext): Boolean = JsonMapperFeature(mapper)
    .inputRules(BlogJson.inputRules)
    .loader(OrmEntityLoader.cdi(current))
    .check(OrmVersionCheck())
    .configure(context)
```

* `OrmEntityLoader.cdi(current)` loads `@PathParam("id") post: BlogPost` from the request's session (chapter 3).
* `OrmVersionCheck()` compares the version a document was read at with the stored one. An editor who saves a post
  someone else changed meanwhile gets 409, and the other editor's work stays.

## Errors as problem documents

A failure a person sees is an RFC 9457 problem document, with the field errors in the mapper's own form, so the browser
shows each at its field:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/Problems.scala#problems
object ApiProblems:
  val Validation = "/problems/validation"
  val Conflict   = "/problems/conflict"

  def answer(status: Int, detail: String, kind: String = ProblemDetails.Blank, fields: Seq[(String, String)] = Nil): Nothing =
    val errors =
      if fields.isEmpty then None
      else Some(Json.Arr(fields.toVector.map((path, message) => new Problem(Vector(path), "invalid", message).toJson)))
    throw new WebApplicationException(new ProblemDetails(status, kind, detail = Some(detail), errors = errors).response)

  /** 400 with one field's message. */
  def invalidField(name: String, message: String): Nothing =
    answer(400, "The request contains invalid values.", Validation, Seq(name -> message))

  /** 409 with a message, and the field it concerns where there is one. */
  def conflict(message: String, field: Option[(String, String)] = None): Nothing =
    answer(409, message, Conflict, field.toSeq)
```

A stale save becomes such a document too:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/Problems.scala#stale
@com.anjunar.scalaee.reflection.annotation.reflect
@com.anjunar.scalaee.rs.ext.Provider
@com.anjunar.scalaee.annotation.Priority(4000)
class StaleConflictMapper extends com.anjunar.scalaee.rs.ext.ExceptionMapper[com.anjunar.scalaee.orm.StaleAggregate]:
  def toResponse(e: com.anjunar.scalaee.orm.StaleAggregate): com.anjunar.scalaee.rs.core.Response =
    new ProblemDetails(409, ApiProblems.Conflict, detail = Some("Someone changed this in the meantime. Reload before editing.")).response
```

## The browser's mapper

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/BlogApi.scala#client-mapper
object BlogJsonClient:
  val mapper: JsonMapper =
    OrmJson.configureClient(JsonMapper.builder.access(AccessControl.permitAll).binding(BindingMode.Annotated).javaTime()).resolver(ClientReferences).build()
```

`OrmJson.configureClient` reads the ids and versions the server writes, so that the next save names the version the
browser read. `ClientReferences` reads a reference in an answer as a reference to its id: the browser has no session
to look roots up in.

The editor sends a copy of the post as it is at the moment of saving, so that keystrokes during the save belong to the
next one:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/PostEditorActions.scala#save
// The document as it is now: later keystrokes belong to the next save.
val body = BlogJsonClient.mapper.read[BlogPost](BlogJsonClient.mapper.write(post))
busy.set(true)
notice.set(Idle)
violations.set(Seq.empty)
generalError.set("")
val call: Future[BlogPost] =
  if (creating) api.changing(api.editorial(_.create(body)))
  else api.changing(api.editorial(_.save(body, body)))
```

A save answers with the post as stored: its new version, the members the server set, and its links. The editor merges
it into what is on the screen.

Next: [5. Accounts](accounts.md).

<!-- pages: written by docsSync -->

---

[← 3. The REST contracts](rest.md) · [Contents](../SUMMARY.md) · [5. Accounts →](accounts.md)
