package com.anjunar.blog.server.posts

import com.anjunar.blog.model.*
import com.anjunar.scalaee.orm.*

/** What an answer adds to a post: its author's name, its tags' names and its cover's size, which the references alone
  * do not carry, and the links to what the caller may do with it.
  */
object PostViews:

  def describe(post: BlogPost)(using session: Session): BlogPost =
    post.writer = post.author.get.id.flatMap(id => session.find[Account](id)).map(author)
    post.tagSummaries = post.tags.snapshot
      .flatMap(_.id)
      .flatMap(id => session.find[BlogTag](id))
      .sortBy(_.slug.get)
      .map(tag)
    post.cover = post.coverImage.get.id.flatMap(id => session.find[Media](id)).map(media)
    post

  def author(account: Account): AuthorSummary = AuthorSummary(account.id.get.toString, account.displayName.get)

  def tag(value: BlogTag): TagSummary = TagSummary(value.id.get.toString, value.slug.get, value.name.get)

  def media(value: Media): MediaSummary = MediaSummary(
    value.id.get.toString,
    value.name.get,
    value.contentType.get,
    value.width.get,
    value.height.get,
    value.byteSize.get
  )

  /** The links of a post as a reader sees it. */
  def publicLinks(post: BlogPost, locale: String, editor: Boolean): Vector[Link] =
    Vector(Some(Link("self", s"/service/blog/posts/${post.slug.get}?locale=$locale"))).flatten ++
      Option.when(editor)(Link("preview", s"/service/editorial/posts/${post.id.get}")).toVector

  // #editorial-links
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
  // #editorial-links

  def summaryLinks(row: BlogPostSummary, editorial: Boolean, editor: Boolean, locale: String): Vector[Link] =
    if editorial then
      val path = s"/service/editorial/posts/${row.id}"
      Vector(Link("self", path), Link("update", path, "PUT"))
    else
      Vector(Link("self", s"/service/blog/posts/${row.slug}?locale=$locale")) ++
        Option.when(editor)(Link("preview", s"/service/editorial/posts/${row.id}")).toVector

  def pageLinks(query: PostQuery, total: Long, editorial: Boolean): Vector[Link] =
    val path = if editorial then "/service/editorial/posts" else "/service/blog/posts"
    def page(rel: String, start: Int) = Link(rel, query.pageUrl(path, start))
    Vector(
      Some(page("self", query.offset)),
      Option.when(editorial)(Link("create", path, "POST")),
      Option.when(query.offset > 0)(page("first", 0)),
      Option.when(query.offset > 0)(page("previous", math.max(0, query.offset - query.limit))),
      Option.when(query.offset.toLong + query.limit < total && query.offset <= Int.MaxValue - query.limit)(
        page("next", query.offset + query.limit)
      )
    ).flatten
