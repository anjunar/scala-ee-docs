package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.{DocPage, DocsCatalog}
import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Anchor.{anchor, href, href_=}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaHidden, ariaHidden_=, ariaLabel, ariaLabel_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.{DocumentHead, ElementComponent, HeadEntry}
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Nav.nav
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

/** One page of the documentation: where it is, its title, its text, the headings of the page beside it, and the pages
  * before and after it. While it is shown, the document's title and description are the page's.
  */
final class DocPageView(page: DocPage, mount: DocsMount, siteName: String = "Scala EE") extends ElementComponent {
  val tagName = "article"

  private val document = DocDocument.parse(page.source)
  private val locale   = page.locale

  override def compose(): Unit = {
    DocumentHead.current(using this).filter(_ => mount.ownsHead).foreach { head =>
      val title = if (page.path == "/") s"$siteName: ${page.title}" else s"${page.title} · $siteName"
      head.bind(HeadEntry.title(title), HeadEntry.meta("description", page.summary))(using this)
    }
    val section = DocsCatalog.sectionOf(page.path, locale).map(_.title).filter(_.nonEmpty)
    val entries = document.outline.filter(entry => entry.level == 2 || entry.level == 3)

    render(this) {
      classes = if (page.path == "/") Seq("doc-page", "doc-page--home") else Seq("doc-page")
      tag("header") {
        classes = "doc-page__header"
        section.foreach { title =>
          paragraph { classes = "doc-page__section"; text(title) {} }
        }
        heading(1) { text(page.title) {} }
      }
      div {
        classes = "doc-page__columns"
        child(new MarkdownView(document, page, mount)) {}
        if (entries.size > 1)
          tag("aside") {
            classes = "doc-toc"
            ariaLabel = DocsMessages.onThisPage
            paragraph { classes = "doc-toc__title"; text(DocsMessages.onThisPage) {} }
            ul {
              entries.foreach { entry =>
                li {
                  classes = s"doc-toc__entry doc-toc__entry--${entry.level}"
                  anchor() { href = s"#${entry.anchor}"; text(entry.title) {} }
                }
              }
            }
          }
      }
      val (before, after) = DocsCatalog.neighbours(page.path)
      if (before.nonEmpty || after.nonEmpty)
        nav {
          classes = "doc-pager"
          ariaLabel = DocsMessages.pagination
          Seq((before, DocsMessages.previous, "previous"), (after, DocsMessages.next, "next")).foreach { (path, direction, kind) =>
            path.flatMap(DocsCatalog.page(_, locale)).foreach { target =>
              routerLink(mount.href(target.path), activeClass = "is-current") {
                classes = Seq("doc-pager__link", s"doc-pager__link--$kind")
                span { classes = "doc-pager__direction"; text(direction) {} }
                span { classes = "doc-pager__title"; text(target.label) {} }
              }
            }
          }
        }
    }
  }
}
