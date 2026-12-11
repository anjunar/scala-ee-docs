package com.anjunar.blog.frontend

import com.anjunar.blog.model.{BlogTag, TagSummary}
import com.anjunar.scalaee.orm.Ref
import com.anjunar.scalaee.property.{ReadOnlyProperty, SetProperty}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.ComboBox
import com.anjunar.scalaee.ui.forms.ComboBox.comboBox
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.i18n.{I18nRuntime, i18n}
import java.util.UUID

/** The post's tags: a multiple choice over the catalogue's tags, kept in step with the post's references. A tag the post
  * has that the loaded pages do not contain stays chosen, under the name the server answered with.
  */
final class TagSelection(
    choices: ReadOnlyProperty[Vector[BlogTag]],
    selected: SetProperty[Ref[BlogTag]],
    known: => Vector[TagSummary]
) extends ElementComponent {
  val tagName = "div"

  private def selectedIds: Set[UUID] = selected.snapshot.flatMap(_.id).toSet

  /** A tag the post names by a summary only. */
  private def stub(summary: TagSummary): BlogTag = {
    val tag = new BlogTag
    tag.id.set(UUID.fromString(summary.id))
    tag.slug.set(summary.slug)
    tag.name.set(summary.name)
    tag
  }

  override def compose(): Unit =
    render(this) {
      classes = "tag-selection"
      comboBox[BlogTag]("tag-choices", standalone = true) { choice ?=>
        id = "post-tags"
        ariaLabelledBy = "post-tags-label"
        AttributeDsl.setAttribute("aria-describedby", "post-tags-help post-tags-errors")
        ComboBox.multiSelect = true
        ComboBox.converter = (tag: BlogTag) => tag.name.get
        ComboBox.identityBy = (tag: BlogTag) => tag.id.get
        ComboBox.selectionText = (values: Seq[BlogTag]) => values.map(_.name.get).mkString(", ")
        choice.placeholder(I18nRuntime.require(using choice).resolveNow(i18n"Choose tags"))
        var syncing = false
        def show(): Unit = {
          val loaded  = choices.get
          val missing = known.filter(summary => !loaded.exists(_.id.get.toString == summary.id)).map(stub)
          val items   = loaded ++ missing.filter(tag => selectedIds.contains(tag.id.get))
          syncing = true
          try {
            ComboBox.items[BlogTag].setAll(items)
            ComboBox.selection[BlogTag].setAll(items.filter(tag => selectedIds.contains(tag.id.get)))
          } finally syncing = false
        }
        choice.own(choices.observe(_ => show()))
        choice.own(selected.onChange { _ =>
          if (!syncing && ComboBox.selection[BlogTag].snapshot.map(_.id.get).toSet != selectedIds) show()
        })
        choice.own(ComboBox.selection[BlogTag].onChange { _ =>
          if (!syncing) {
            val chosen = ComboBox.selection[BlogTag].snapshot
            syncing = true
            try selected.setAll(chosen.map(tag => Ref[BlogTag](tag.id.get)))
            finally syncing = false
          }
        })
      }
    }
}
