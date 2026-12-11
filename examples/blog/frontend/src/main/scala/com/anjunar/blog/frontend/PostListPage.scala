package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogPostSummary, Page}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.i18n.{I18n, i18n}
import com.anjunar.scalaee.ui.html.Article
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.statement.when
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Nav.nav
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Section.section
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.property.ListProperty
import com.anjunar.scalaee.ui.statement.foreach
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

import scala.scalajs.js
import scala.scalajs.js.URIUtils.encodeURIComponent
import com.anjunar.scalaee.ui.html.ElementComponent

final class PostListPage(table: Page[BlogPostSummary], search: PostSearch, actions: BlogActions)
    extends ElementComponent {
  val tagName = "div"
  private val offset = search.offset
  private val pageSize = search.limit
  private val posts = ListProperty(table.rows*)

  override def compose(): Unit = {
    PageHead.bindList(search, search.offset > 0 && table.rows.isEmpty)(using this)
    render(this) {
      section {
        classes = "introduction"
        ariaLabelledBy = "page-title"
        paragraph { classes = "eyebrow"; text(i18n"The Anjunar journal") {} }
        heading(1) {
          id = "page-title"
          text(i18n"From idea to working software.") {}
        }
        paragraph {
          classes = "introduction-copy"
          text(i18n"Notes on Scala, the web, and the decisions in between.") {}
        }
      }
      child(new PostSearchForm(search)) {}
      section {
        id = "posts"
        ariaLabelledBy = "posts-title"
        div {
          classes = "list-heading"
          div {
            heading(2) {
              id = "posts-title"; text(if (search.query.nonEmpty) i18n"Search results" else i18n"Latest posts") {}
            }
            paragraph {
              classes = "list-note"
              text(i18n"Showing ${I18n.named("count", table.rows.size)} of ${I18n.named("total", table.size)} posts") {}
            }
          }
          if (table.rows.nonEmpty) {
            button(i18n"Show summaries") {
              buttonType("button")
              ariaPressed = actions.showSummaries
              ariaControls = "post-list"
              onClick(_ => actions.toggleSummaries())
            }
          }
        }
        if (table.rows.isEmpty) {
          paragraph {
            classes = "empty-state"
            text(if (table.size == 0 && search.filtered) i18n"No posts match your search."
            else if (table.size == 0) i18n"No posts have been published yet."
            else i18n"There are no posts on this page.") {}
          }
          if (offset > 0) {
            routerLink(search.copy(offset = 0).url) {
              text(if (search.filtered) i18n"First matching page" else i18n"Back to latest posts") {}
            }
          }
        } else {
          // #list
          ul {
            id = "post-list"
            classes = "post-list"
            role = "list"
            foreach(posts) { post =>
              li {
                child(new Article) {
                  classes = "post"
                  ariaLabelledBy = s"post-${post.id}"
                  paragraph {
                    classes = "post-date"
                    text(post.publishedAt.fold("")(_.toString.take(10))) {}
                  }
                  div {
                    classes = "post-copy"
                    lang = post.contentLocale
                    heading(3) {
                      id = s"post-${post.id}"
                      routerLink(s"/posts/${encodeURIComponent(post.slug)}") {
                        text(post.title) {}
                      }
                    }
                    when(actions.showSummaries) {
                      if (post.summary.exists(_.nonEmpty)) {
                        paragraph {
                          classes = "post-summary"
                          text(post.summary.getOrElse("")) {}
                        }
                      }
                    }
                  }
                }
              }
            }
          }
          // #list
          nav {
            classes = "pagination"
            ariaLabel = i18n"Post pages"
            if (offset > 0) {
              routerLink(search.copy(offset = math.max(0, offset - pageSize)).url) {
                text(i18n"Previous page") {}
              }
            }
            if (offset.toLong + pageSize < table.size && offset <= Int.MaxValue - pageSize) {
              routerLink(search.copy(offset = offset + pageSize).url) {
                text(i18n"Next page") {}
              }
            }
          }
        }
      }
    }
  }
}
