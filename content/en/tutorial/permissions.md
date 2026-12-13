# 6. Who may do what

The blog defines two roles: readers browsing published posts, and administrators writing, publishing, and managing
taxonomy. The server enforces every rule unconditionally and emits hypermedia links (`$links`) telling the browser which
actions are valid for the current state.

## The server decides

Every editorial method starts with `caller.requireAdmin()` (chapter 3), which answers 401 without a session and 403
for a reader. What the server checks beyond the role, a slug that is free or a post that has content before it is
published, is checked in the same transaction as the change.

What a member of the model allows is in the model and the server's mapper: members without `@JsonProperty` never
leave the server (chapter 1), and members ignored on input are never written from a request (chapter 4).

## Links say what is allowed

An answer carries links: what the caller may do next, and how.

```scala src=blog/model/src/main/scala/com/anjunar/blog/model/Links.scala#linked
/** A link of an answer (`$links`): what the caller may do next, and how. A browser follows only the links an answer
  * carries, so an action it does not see is one it may not take.
  */
@reflect
final case class Link(
    @JsonProperty rel: String,
    @JsonProperty url: String,
    @JsonProperty method: String = "GET"
)

/** An answer with its links. They are never stored, and the server's mapper ignores them on input. */
@reflect
trait Linked:

  @Transient
  @JsonProperty("$links")
  @JsonAlways
  var links: Vector[Link] = Vector.empty

  def link(rel: String): Option[Link] = links.find(_.rel == rel)
```

A post in the editor gets the links its state allows:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/posts/PostViews.scala#editorial-links
/** The links of a post in the editor. */
def editorialLinks(post: BlogPost): Vector[Link] =
  val path = s"/service/editorial/posts/${post.id.get}"
  Vector(
    Some(Link("self", path)),
    Some(Link("update", path, "PUT")),
    Some(Link("translation", s"$path/translations/de")),
    Option.when(!post.published && PostDocument.hasContent(post.content.get, post.contentFormat.get))(Link("publish", s"$path/publish", "POST")),
    Option.when(post.published)(Link("retract", s"$path/retract", "POST")),
    Option.when(post.published)(Link("public", s"/service/blog/posts/${post.slug.get}"))
  ).flatten
```

`publish` appears only for a draft with content, `retract` only for a published post. The session's state carries the
links of the editorial areas, for an administrator only:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/resources/AuthResource.scala#state
private def state(token: String, account: Option[Account], admin: Boolean = caller.admin): SessionState =
  val result = SessionState(token, account)
  result.links =
    if admin then
      Vector(
        Link("editorial", "/service/editorial/posts"),
        Link("uploadImage", "/service/editorial/media", "POST"),
        Link("authors", "/service/editorial/authors"),
        Link("tags", "/service/editorial/tags")
      )
    else Vector.empty
  result
```

The browser follows only the links an answer carries. A route that needs one refuses the page without it:

```scala src=blog/frontend/src/main/scala/com/anjunar/blog/frontend/BlogRoutes.scala#edit-route
Route.view("/editorial/posts/:id/edit") { context =>
  val named = postNamed(context.pathParams("id"))
  api.editorial(_.read(named)).zip(catalog()).map { (post, options) =>
    if post.link("update").isEmpty then throw new HttpFailure(403)
    new PostEditorPage(post, api, options)
  }
},
```

So the browser never offers an action the server would refuse, and the rule lives in one place, the server. A
button the browser hides is still refused by the server if someone sends the request by hand.

## Requests from other sites

A signed-in editor's browser sends the session cookie with every request, also one another site makes it send. So
every changing request needs a token that only the blog's own pages know:

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/security/Security.scala#csrf
/** Every changing request needs the session's CSRF token; every answer of the API is not to be cached. */
@Provider
@Priority(2200)
class CsrfFilter @Inject() (caller: Caller) extends ContainerRequestFilter, ContainerResponseFilter:

  override def filter(request: ContainerRequestContext): Unit =
    if !Set("GET", "HEAD", "OPTIONS").contains(request.method) then caller.checkCsrf()
```

The session's state answer carries the token; the browser's client filter puts it into `X-CSRF-Token` on every changing
call (chapter 3). The caller bean compares it with the session's in constant time, and refuses a request that the
browser marks as sent by another site (`Sec-Fetch-Site: cross-site`):

```scala src=blog/backend/src/main/scala/com/anjunar/blog/server/security/Security.scala#check-csrf
def checkCsrf(): Unit =
  val supplied = request.getHeader("X-CSRF-Token").getOrElse("")
  val expected = request.getSession(false).flatMap(_.getAttribute(SessionKeys.Csrf)).map(_.toString)
  val crossSite = request.getHeader("Sec-Fetch-Site").contains("cross-site")
  if crossSite || supplied.length > 128 ||
    !expected.exists(token => Crypto.constantTimeEquals(token.getBytes(UTF_8), supplied.getBytes(UTF_8)))
  then throw new WebApplicationException(Response.status(403).build())
```

The session cookie is `HttpOnly` and `SameSite=Lax` besides.

## When the rules are per member

The blog's permissions are per role and per action, so roles and links are enough. An application whose rules are per
member, a field only the owner sees or a field only an editor may change, states them once as the Property Policy:
rules per type and property, which the JSON mapper asks on every read and write and the ORM's queries filter by. The
[Property Policy guide](../guides/property/policy.md) shows them.

Next: [7. The pages](pages.md).

<!-- pages: written by docsSync -->

---

[← 5. Accounts](accounts.md) · [Contents](../SUMMARY.md) · [7. The pages →](pages.md)
