package com.anjunar.blog.frontend

import com.anjunar.blog.model.BlogTag
import org.scalajs.dom
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.i18n.i18n
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.statement.when
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Label.label
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.statement.foreach
import com.anjunar.scalaee.ui.forms.Form.{form, editable, editable_=}
import com.anjunar.scalaee.ui.forms.Input.input
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

import scala.concurrent.ExecutionContext
import scala.scalajs.js
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.property.Subscription

final class RelationshipPage(initial: CatalogData, api: BlogApi)(using ExecutionContext)
    extends ElementComponent {
  val tagName = "section"
  private val catalog = new CatalogState(initial, api)

  override def compose(): Unit = {
    own(Subscription.onClose { catalog.dispose() })
    render(this) {
      classes = "relationship-page"
      heading(1) { text(i18n"Authors and tags") {} }
      paragraph { text(i18n"Set public author names and maintain the tags shared by your posts.") {} }
      when(catalog.saved) { paragraph { role = "status"; text(i18n"Changes saved.") {} } }
      when(catalog.failed) { paragraph { role = "alert"; text(i18n"More entries could not be loaded. Try again.") {} } }
      heading(2) { text(i18n"Authors") {} }
      paragraph {
        text(i18n"Only active administrators can be selected as authors. Existing posts keep their attribution.") {}
      }
      foreach(catalog.authors) { row => child(new AuthorEditor(row, api, catalog.recordAuthor)) {} }
      when(catalog.nextAuthors.map(_.nonEmpty)) {
        button(i18n"Load more authors") {
          buttonType("button"); disabled = catalog.busy; onClick(_ => catalog.moreAuthors())
        }
      }
      heading(2) { text(i18n"Tags") {} }
      if (catalog.createTag.nonEmpty) child(new TagEditor(new BlogTag(), api, catalog.recordTag)) {}
      foreach(catalog.tags) { row => child(new TagEditor(row, api, catalog.recordTag)) {} }
      when(catalog.nextTags.map(_.nonEmpty)) {
        button(i18n"Load more tags") { buttonType("button"); disabled = catalog.busy; onClick(_ => catalog.moreTags()) }
      }
      paragraph { routerLink("/editorial") { text(i18n"Back to editorial") {} } }
    }
  }
}
