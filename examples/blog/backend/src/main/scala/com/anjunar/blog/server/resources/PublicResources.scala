package com.anjunar.blog.server.resources

import com.anjunar.blog.model.*
import com.anjunar.blog.rest.{BlogPostsApi, HealthApi, PostSearch}
import com.anjunar.blog.server.posts.{Localization, PostQuery, PostViews}
import com.anjunar.scalaee.cdi.inject.Inject
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.orm.cdi.CurrentSession
import com.anjunar.blog.model.Page
import com.anjunar.scalaee.rs.{NotFoundException, ServiceUnavailableException}

import scala.concurrent.Future
import scala.util.control.NonFatal

/** `/health/live` answers while the server runs; `/health/ready` while PostgreSQL answers too. */
class HealthResource @Inject() (database: Database) extends HealthApi:
  override def live(): Future[String] = Future.successful("UP\n")

  override def ready(): Future[String] =
    try
      database.ping()
      Future.successful("UP\n")
    catch case NonFatal(_) => throw new ServiceUnavailableException("The database is not available")

/** The public posts: the published ones, in English or German. */
class BlogPostsResource @Inject() (current: CurrentSession) extends BlogPostsApi:

  override def list(search: PostSearch): Future[Page[BlogPostSummary]] =
    given Session = current.get
    val query         = PostQuery.parse(search, editorial = false)
    val (rows, total) = query.run
    rows.foreach(row => row.links = PostViews.summaryLinks(row, editorial = false, editor = false, query.locale))
    val page = Page(rows, total)
    page.links = PostViews.pageLinks(query, total, editorial = false)
    Future.successful(page)

  override def read(slug: String, locale: Option[String]): Future[BlogPost] =
    given Session = current.get
    val language = Localization.parse(locale)
    val post = summon[Session].query[BlogPost]
      .where(p => p.slug === slug && p.status === BlogPostStatus.PUBLISHED)
      .option
      .getOrElse(throw new NotFoundException())
    Localization.select(post, language)
    PostViews.describe(post)
    post.links = PostViews.publicLinks(post, language, editor = false)
    Future.successful(post)
