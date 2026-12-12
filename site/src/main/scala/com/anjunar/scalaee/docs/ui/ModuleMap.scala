package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.{DocsCatalog, Family, FamilyMember}
import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, role, role_=, tabIndex, tabIndex_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

/** The family as a map: its members in four rows, the foundation at the bottom. Pointing at a member, or moving the
  * focus to it, marks what it builds on and what it has modules for, and the line below the map says so in words.
  */
final class ModuleMap(mount: DocsMount) extends ElementComponent {
  val tagName = "figure"

  private val active = Property(Option.empty[String])

  override def compose(): Unit = {
    render(this) {
      classes = "doc-map"
      role = "group"
      ariaLabel = DocsMessages.moduleMap
      Family.rows.zipWithIndex.foreach { (title, row) =>
        div {
          classes = "doc-map__row"
          span { classes = "doc-map__row-title"; text(title) {} }
          div {
            classes = "doc-map__members"
            Family.members.filter(_.row == row).foreach(member)
          }
        }
      }
      tag("figcaption") {
        classes = "doc-map__legend"
        AttributeDsl.setAttribute("aria-live", "polite")
        text(active.map {
          case None     => "Point at a member, or move the focus to it, to see what it builds on."
          case Some(id) => ModuleMap.sentence(Family.member(id))
        }) {}
      }
    }
  }

  private def member(value: FamilyMember)(using ElementComponent): Unit =
    div {
      classes = "doc-map__member"
      tabIndex = 0
      classIf("is-active", active.map(_.contains(value.id)))
      classIf("is-needed", active.map(_.exists(id => Family.member(id).buildsOn.contains(value.id))))
      classIf("is-optional", active.map(_.exists(id => Family.member(id).worksWith.contains(value.id))))
      on("mouseenter") { _ => active.set(Some(value.id)) }
      on("mouseleave") { _ => if (active.get.contains(value.id)) active.set(None) }
      on("focus") { _ => active.set(Some(value.id)) }
      on("blur") { _ => if (active.get.contains(value.id)) active.set(None) }
      if (DocsCatalog.page(value.guide).isDefined)
        routerLink(mount.href(value.guide), activeClass = "is-current") { classes = "doc-map__name"; text(value.name) {} }
      else span { classes = "doc-map__name"; text(value.name) {} }
      span { classes = "doc-map__role"; text(value.standsFor) {} }
    }
}

object ModuleMap {

  /** What a member needs, in a sentence. */
  def sentence(member: FamilyMember): String = {
    def names(ids: Seq[String]): String = ids.map(Family.member(_).name).mkString(", ")
    val core =
      if (member.buildsOn.isEmpty) s"${member.name} needs no other member."
      else s"${member.name} builds on ${names(member.buildsOn)}."
    if (member.worksWith.isEmpty) core else s"$core It has modules for ${names(member.worksWith)}."
  }
}
