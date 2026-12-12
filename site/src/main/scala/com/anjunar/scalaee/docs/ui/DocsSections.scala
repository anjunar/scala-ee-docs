package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.DocsCatalog
import com.anjunar.scalaee.property.ReadOnlyProperty
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.statement.dynamic

/** The areas of the documentation as tabs, for a site's header: Start, Tutorial, Guides and the others `SUMMARY.md`
  * names with `## Title`. A tab leads to its area's first page, and the area of the page shown is marked.
  *
  * @param currentPath the application's current path ([[DocsPath]])
  * @param locale      the reader's language
  */
final class DocsSections(mount: DocsMount, currentPath: ReadOnlyProperty[String], locale: ReadOnlyProperty[String])
    extends ElementComponent {
  val tagName = "nav"

  override def compose(): Unit =
    render(this) {
      classes = "doc-tabs"
      ariaLabel = DocsMessages.sections
      dynamic(locale) { language =>
        val shown = currentPath.map(path => mount.pageOf(path).flatMap(DocsCatalog.place(_, language)).map(_.area))
        DocsCatalog.areas(language).foreach { (area, section) =>
          section.paths.headOption.foreach { first =>
            routerLink(mount.href(first), activeClass = "is-within") {
              classes = "doc-tabs__tab"
              classIf("is-current", shown.map(_.contains(area)))
              AttributeDsl.setAttribute("aria-current", shown.map(current => if (current.contains(area)) "true" else "false"))
              text(section.title) {}
            }
          }
        }
      }
    }
}

object DocsSections {

  def docsSections(mount: DocsMount, currentPath: ReadOnlyProperty[String], locale: ReadOnlyProperty[String])(using
      AbstractComponent
  ): DocsSections = child(new DocsSections(mount, currentPath, locale)) {}
}
