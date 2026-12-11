package com.anjunar.blog.frontend

import com.anjunar.blog.model.{Account, BlogTag, Link}
import com.anjunar.blog.rest.CatalogSearch
import com.anjunar.scalaee.property.{ListProperty, Property}
import scala.concurrent.ExecutionContext
import scala.util.{Failure, Success}

/** The authors and tags the editors choose from, a page at a time. */
final class CatalogState(initial: CatalogData, api: BlogApi)(using ExecutionContext) {
  val authors: ListProperty[Account]          = ListProperty(initial.authors.rows*)
  val tags: ListProperty[BlogTag]             = ListProperty(initial.tags.rows*)
  val nextAuthors: Property[Option[Link]]     = Property(initial.authors.link("next"))
  val nextTags: Property[Option[Link]]        = Property(initial.tags.link("next"))
  val busy: Property[Boolean]                 = Property(false)
  val failed: Property[Boolean]               = Property(false)
  val saved: Property[Boolean]                = Property(false)
  val createTag: Option[Link]                 = initial.tags.link("create")
  private var disposed                        = false

  /** The page a `next` link names: its offset and limit. */
  private def pageOf(link: Link): CatalogSearch = {
    val query  = link.url.dropWhile(_ != '?').drop(1).split('&').flatMap(_.split('=') match {
      case Array(name, value) => Some(name -> value)
      case _                  => None
    }).toMap
    CatalogSearch(query.get("offset").flatMap(_.toIntOption).getOrElse(0), query.get("limit").flatMap(_.toIntOption).getOrElse(20))
  }

  def moreAuthors(): Unit = nextAuthors.get.foreach { link =>
    if (!busy.get) {
      busy.set(true); failed.set(false)
      api.authors(_.list(pageOf(link))).onComplete {
        case Success(page) if !disposed =>
          page.rows.filterNot(row => authors.snapshot.exists(_.id.get == row.id.get)).foreach(authors.add)
          nextAuthors.set(page.link("next")); busy.set(false)
        case Failure(_) if !disposed => failed.set(true); busy.set(false)
        case _                       => ()
      }
    }
  }

  def moreTags(): Unit = nextTags.get.foreach { link =>
    if (!busy.get) {
      busy.set(true); failed.set(false)
      api.tags(_.list(pageOf(link))).onComplete {
        case Success(page) if !disposed =>
          page.rows.filterNot(row => tags.snapshot.exists(_.id.get == row.id.get)).foreach(tags.add)
          nextTags.set(page.link("next")); busy.set(false)
        case Failure(_) if !disposed => failed.set(true); busy.set(false)
        case _                       => ()
      }
    }
  }

  def recordAuthor(value: Account): Unit = {
    authors.snapshot.indexWhere(_.id.get == value.id.get) match {
      case -1    => authors.add(value)
      case index => authors.update(index, value)
    }
    saved.set(true)
  }

  def recordTag(value: BlogTag): Unit = {
    tags.snapshot.indexWhere(_.id.get == value.id.get) match {
      case -1    => tags.add(value)
      case index => tags.update(index, value)
    }
    saved.set(true)
  }

  def dispose(): Unit = disposed = true
}
