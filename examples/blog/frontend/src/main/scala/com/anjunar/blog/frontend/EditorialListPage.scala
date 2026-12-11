package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogPostStatus, BlogPostSummary, Page}
import com.anjunar.scalaee.property.ListProperty
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Nav.nav
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.i18n.{I18n, i18n}
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.statement.foreach

/** The editors' list of posts, drafts included. */
final class EditorialListPage(table: Page[BlogPostSummary], search: PostSearch) extends ElementComponent {
  val tagName      = "section"
  private val rows = ListProperty(table.rows*)

  override def compose(): Unit =
    render(this) {
      classes = "editorial-list"
      paragraph { classes = "eyebrow"; text(i18n"Your workspace") {} }
      heading(1) { text(i18n"Editorial") {} }
      paragraph { text(i18n"Preview drafts and manage publication.") {} }
      if (table.link("create").nonEmpty) {
        paragraph { routerLink("/editorial/new") { text(i18n"New post") {} } }
        paragraph { routerLink("/editorial/relationships") { text(i18n"Manage authors and tags") {} } }
      }
      child(new PostSearchForm(search)) {}
      paragraph {
        classes = "list-note"
        text(i18n"Showing ${I18n.named("count", table.rows.size)} of ${I18n.named("total", table.size)} posts") {}
      }
      if (table.rows.isEmpty) {
        paragraph {
          text(if (search.filtered && table.size == 0) i18n"No posts match your search."
          else i18n"No posts on this page.") {}
        }
        if (search.offset > 0) {
          routerLink(search.copy(offset = 0).url) { text(i18n"First matching page") {} }
        }
      }
      ul {
        classes = "editorial-posts"
        foreach(rows) { row =>
          li {
            heading(2) {
              routerLink(s"/editorial/posts/${row.id}") { text(row.title) {} }
            }
            paragraph {
              classes = "publication-status"
              text(if (row.status == BlogPostStatus.PUBLISHED) i18n"Published" else i18n"Draft") {}
            }
            paragraph { text(row.summary.getOrElse("")) {} }
          }
        }
      }
      nav {
        classes = "pagination"
        ariaLabel = i18n"Editorial pages"
        for (relation <- Seq("previous", "next"); link <- table.link(relation)) {
          // The server's page link carries the query; the page's own address is the editorial list with it.
          routerLink(s"/editorial${link.url.dropWhile(_ != '?')}") {
            text(if (relation == "previous") i18n"Previous page" else i18n"Next page") {}
          }
        }
      }
      routerLink("/account") { text(i18n"Your account") {} }
    }
}
