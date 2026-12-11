package com.anjunar.blog.server.resources

import java.time.Instant

import scala.concurrent.Future

import com.anjunar.blog.model.*
import com.anjunar.blog.model.Page
import com.anjunar.blog.rest.*
import com.anjunar.blog.server.ApiProblems
import com.anjunar.blog.server.media.MediaLifecycle
import com.anjunar.blog.server.posts.{PostQuery, PostViews}
import com.anjunar.blog.server.security.Caller
import com.anjunar.scalaee.cdi.inject.Inject
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.cdi.CurrentSession
import com.anjunar.scalaee.rs.{BadRequestException, NotFoundException}

/** What a post or a translation shows of the uploads: derived from the document, never taken from the wire (the
  * original's `PostMedia`), and each image one the editor may use.
  */
object PostMedia:

  def resolve(content: String, format: ContentFormat, lifecycle: MediaLifecycle)(using session: Session): Vector[Ref[Media]] =
    val ids =
      if format == ContentFormat.MARKDOWN then
        PostDocument.inspect(content).fold(message => ApiProblems.invalidField("content", message), _.images)
      else Set.empty
    ids.toVector.sortBy(_.toString).map { id =>
      session.find[Media](id, LockWait.Wait).filter(lifecycle.canUse) match
        case Some(media) => Ref.of(media)
        case None => ApiProblems.invalidField("content", "An embedded image is unavailable or belongs to another account.")
    }

/** The checks of a post's document beyond its members' constraints (the original's `isDocumentConsistent`,
  * `isCoverConsistent`, the free slug, and references that must name something).
  */
private object PostRules:

  def check(post: BlogPost, lifecycle: MediaLifecycle)(using session: Session): Unit =
    val slug = post.slug.get
    val own   = post.id.get
    val taken = session.query[BlogPost].where(p => p.slug === slug && p.id =!= own).exists
    if taken then ApiProblems.conflict("This slug is already used by another post.", Some("slug" -> "Choose an unused slug."))
    post.coverImage.get.id.foreach { id =>
      if !post.coverAlt.get.exists(!_.isBlank) then ApiProblems.invalidField("coverAlt", "A cover image needs alternative text.")
      if !session.find[Media](id).exists(lifecycle.canUse) then
        ApiProblems.invalidField("coverImage", "The cover image is unavailable or belongs to another account.")
    }
    post.author.get.id.foreach { id =>
      if !session.find[Account](id).exists(a => a.administrator && !a.locked.get) then
        ApiProblems.invalidField("author", "Choose an available author.")
    }
    post.tags.snapshot.flatMap(_.id).foreach { id =>
      if session.find[BlogTag](id).isEmpty then ApiProblems.invalidField("tags", "Choose existing tags.")
    }
    post.inlineMedia.setAll(PostMedia.resolve(post.content.get, post.contentFormat.get, lifecycle))

// #posts-resource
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
// #posts-resource

  // #publish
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
  // #publish

  override def retract(post: BlogPost): Future[BlogPost] =
    given session: Session = current.get
    caller.requireAdmin()
    val locked = session.find[BlogPost](post.id.get, LockWait.Wait).getOrElse(throw new NotFoundException())
    if !locked.published then ApiProblems.conflict("This post is already a draft.")
    locked.status.set(BlogPostStatus.DRAFT)
    locked.publishedAt.set(None)
    session.save(locked)
    Future.successful(result(locked))

  private def result(post: BlogPost)(using Session): BlogPost =
    PostViews.describe(post)
    post.links = PostViews.editorialLinks(post)
    post

/** The German translation of a post: its own draft and publication beside the post's. */
class EditorialTranslationsResource @Inject() (current: CurrentSession, caller: Caller, lifecycle: MediaLifecycle)
    extends EditorialTranslationsApi:

  override def read(post: BlogPost): Future[BlogPostTranslation] =
    given Session = current.get
    caller.requireAdmin()
    val translation = find(post).getOrElse {
      val value = new BlogPostTranslation
      value.post.set(Ref.of(post))
      value
    }
    Future.successful(result(post, translation))

  override def create(post: BlogPost, body: BlogPostTranslation): Future[BlogPostTranslation] =
    given session: Session = current.get
    caller.requireAdmin()
    val locked = session.find[BlogPost](post.id.get, LockWait.Wait).getOrElse(throw new NotFoundException())
    if find(locked).nonEmpty then ApiProblems.conflict("This translation already exists. Reload before editing.")
    if session.find[BlogPostTranslation](body.id.get).isDefined then throw new BadRequestException()
    body.post.set(Ref.of(locked))
    body.locale.set(BlogPostTranslation.Locale)
    body.inlineMedia.setAll(PostMedia.resolve(body.content.get, ContentFormat.MARKDOWN, lifecycle))
    session.save(body)
    Future.successful(result(locked, body))

  override def save(post: BlogPost, translation: BlogPostTranslation, body: BlogPostTranslation): Future[BlogPostTranslation] =
    given session: Session = current.get
    caller.requireAdmin()
    belongs(post, translation)
    translation.inlineMedia.setAll(PostMedia.resolve(translation.content.get, ContentFormat.MARKDOWN, lifecycle))
    session.save(translation)
    Future.successful(result(post, translation))

  override def publish(post: BlogPost, translation: BlogPostTranslation): Future[BlogPostTranslation] =
    given session: Session = current.get
    caller.requireAdmin()
    belongs(post, translation)
    if translation.published.get || !PostDocument.hasContent(translation.content.get, ContentFormat.MARKDOWN) then
      ApiProblems.conflict("Only a saved draft with content can be published.")
    translation.published.set(true)
    session.save(translation)
    Future.successful(result(post, translation))

  override def retract(post: BlogPost, translation: BlogPostTranslation): Future[BlogPostTranslation] =
    given session: Session = current.get
    caller.requireAdmin()
    belongs(post, translation)
    if !translation.published.get then ApiProblems.conflict("This translation is already a draft.")
    translation.published.set(false)
    session.save(translation)
    Future.successful(result(post, translation))

  private def belongs(post: BlogPost, translation: BlogPostTranslation): Unit =
    if !translation.post.get.id.contains(post.id.get) then throw new NotFoundException()

  private def find(post: BlogPost)(using session: Session): Option[BlogPostTranslation] =
    session.query[BlogPostTranslation]
      .where(t => t.post.is(post) && t.locale === BlogPostTranslation.Locale)
      .option

  private def result(post: BlogPost, value: BlogPostTranslation): BlogPostTranslation =
    val base = s"/service/editorial/posts/${post.id.get}/translations"
    val id = value.id.get
    value.links =
      if value.version.get < 0 then Vector(Link("self", s"$base/de"), Link("create", s"$base/de", "POST"))
      else
        Vector(
          Some(Link("self", s"$base/de")),
          Some(Link("update", s"$base/$id", "PUT")),
          if value.published.get then Some(Link("retract", s"$base/$id/retract", "POST"))
          else Option.when(PostDocument.hasContent(value.content.get, ContentFormat.MARKDOWN))(
            Link("publish", s"$base/$id/publish", "POST")
          )
        ).flatten
    value

/** Paging of the editors' catalogues (the original's `CatalogParams`). */
private object Catalog:

  def parse(search: CatalogSearch): (Int, Int) =
    val offset = search.offset.getOrElse("0").toIntOption.filter(_ >= 0)
      .getOrElse(ApiProblems.answer(400, "offset must be a nonnegative integer"))
    val limit = search.limit.getOrElse("20").toIntOption.filter(value => value >= 1 && value <= 100)
      .getOrElse(ApiProblems.answer(400, "limit must be between 1 and 100"))
    (offset, limit)

  def links(path: String, offset: Int, limit: Int, total: Long, create: Boolean): Vector[Link] =
    def page(rel: String, start: Int) = Link(rel, s"$path?offset=$start&limit=$limit")
    Vector(
      Some(page("self", offset)),
      Option.when(create)(Link("create", path, "POST")),
      Option.when(offset > 0)(page("previous", math.max(0, offset - limit))),
      Option.when(offset.toLong + limit < total)(page("next", offset + limit))
    ).flatten

/** Shared tags: their slugs are unique, removing one from a post never deletes it. */
class EditorialTagsResource @Inject() (current: CurrentSession, caller: Caller) extends EditorialTagsApi:

  override def list(search: CatalogSearch): Future[Page[BlogTag]] =
    given session: Session = current.get
    caller.requireAdmin()
    val (offset, limit) = Catalog.parse(search)
    val query = session.query[BlogTag]
    val total = query.count
    val rows  = query.orderBy(t => lower(t.name.col).asc).orderBy(_.id.asc).offset(offset).limit(limit).list.toVector
    rows.foreach(result)
    val page = Page[BlogTag](rows, total)
    page.links = Catalog.links("/service/editorial/tags", offset, limit, total, create = true)
    Future.successful(page)

  override def create(body: BlogTag): Future[BlogTag] =
    given session: Session = current.get
    caller.requireAdmin()
    if session.find[BlogTag](body.id.get).isDefined then throw new BadRequestException()
    requireFreeSlug(body)
    session.save(body)
    Future.successful(result(body))

  override def save(tag: BlogTag, body: BlogTag): Future[BlogTag] =
    given session: Session = current.get
    caller.requireAdmin()
    requireFreeSlug(tag)
    session.save(tag)
    Future.successful(result(tag))

  private def requireFreeSlug(tag: BlogTag)(using session: Session): Unit =
    val slug = tag.slug.get
    val own   = tag.id.get
    val taken = session.query[BlogTag].where(t => t.slug === slug && t.id =!= own).exists
    if taken then ApiProblems.conflict("This slug is already used by another tag.", Some("slug" -> "Choose an unused slug."))

  private def result(tag: BlogTag): BlogTag =
    tag.links = Vector(Link("update", s"/service/editorial/tags/${tag.id.get}", "PUT"))
    tag

/** The accounts a post can name as its author: administrators that are not locked. Only the display name changes. */
class EditorialAuthorsResource @Inject() (current: CurrentSession, caller: Caller) extends EditorialAuthorsApi:

  override def list(search: CatalogSearch): Future[Page[Account]] =
    given session: Session = current.get
    caller.requireAdmin()
    val (offset, limit) = Catalog.parse(search)
    val query = session.query[Account].where(a => a.role === AccountRole.ADMIN && a.locked === false)
    val total = query.count
    val rows = query
      .orderBy(a => lower(a.displayName.col.asInstanceOf[Expr[String]]).asc)
      .orderBy(_.id.asc)
      .offset(offset)
      .limit(limit)
      .list
      .toVector
    rows.foreach(result)
    val page = Page[Account](rows, total)
    page.links = Catalog.links("/service/editorial/authors", offset, limit, total, create = false)
    Future.successful(page)

  override def save(account: Account, body: Account): Future[Account] =
    given session: Session = current.get
    caller.requireAdmin()
    if account.locked.get || !account.administrator then
      throw new com.anjunar.scalaee.rs.ForbiddenException()
    account.displayName.set(account.displayName.get.map(_.trim).filter(_.nonEmpty))
    if account.displayName.get.exists(_.length > 120) then
      ApiProblems.invalidField("displayName", "Use at most 120 characters.")
    session.save(account)
    Future.successful(result(account))

  private def result(account: Account): Account =
    account.links = Vector(Link("update", s"/service/editorial/authors/${account.id.get}", "PUT"))
    account
