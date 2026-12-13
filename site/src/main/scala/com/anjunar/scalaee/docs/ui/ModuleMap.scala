package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.{DocsCatalog, Family, FamilyMember}
import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.property.{Property, ReadOnlyProperty, computed}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, role, role_=, tabIndex, tabIndex_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.{on, onClick}
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import org.scalajs.dom

/** The family as a map: its members in four rows, the foundation at the bottom. Hovering, focusing or clicking a member
  * highlights what it builds on and what it has optional integration modules for, and the detail bar below explains the
  * relationship and lists its target runtimes.
  */
final class ModuleMap(mount: DocsMount) extends ElementComponent {
  val tagName = "figure"

  private val hovered = Property(Option.empty[String])
  private val pinned  = Property(Option.empty[String])
  private val active: ReadOnlyProperty[Option[String]] = computed { pinned().orElse(hovered()) }

  override def compose(): Unit = {
    render(this) {
      classes = "doc-map"
      role = "group"
      ariaLabel = DocsMessages.moduleMap
      div {
        classes = "doc-map__key"
        span {
          classes = "doc-map__swatch doc-map__swatch--active"
          text("Selected") {}
        }
        span {
          classes = "doc-map__swatch doc-map__swatch--needed"
          text("Builds on") {}
        }
        span {
          classes = "doc-map__swatch doc-map__swatch--optional"
          text("Optional integration") {}
        }
        span {
          classes = "doc-map__hint"
          text(pinned.map(p => if (p.isDefined) "Click card again to unlock" else "Hover or click to trace")) {}
        }
      }
      Family.rows.zipWithIndex.foreach { (title, row) =>
        val rowMembers = Family.members.filter(_.row == row)
        div {
          classes = "doc-map__row"
          span { classes = "doc-map__row-title"; text(title) {} }
          div {
            classes = Seq("doc-map__members", s"doc-map__members--${rowMembers.size}")
            rowMembers.foreach(member)
          }
        }
      }
      tag("figcaption") {
        classes = "doc-map__legend"
        AttributeDsl.setAttribute("aria-live", "polite")
        span {
          classes = "doc-map__legend-text"
          text(active.map {
            case None     => "Hover, focus, or click a member to trace its dependencies. Click a name to open its guide."
            case Some(id) => ModuleMap.sentence(Family.member(id))
          }) {}
        }
        span {
          classes = "doc-map__legend-platforms"
          classIf("is-visible", active.map(_.isDefined))
          text(active.map {
            case None     => ""
            case Some(id) => Family.member(id).platforms.mkString(" · ")
          }) {}
        }
      }
    }
  }

  private def member(value: FamilyMember)(using ElementComponent): Unit =
    div {
      classes = "doc-map__member"
      tabIndex = 0
      classIf("is-active", active.map(_.contains(value.id)))
      classIf("is-pinned", pinned.map(_.contains(value.id)))
      classIf("is-needed", active.map(_.exists(id => Family.member(id).buildsOn.contains(value.id))))
      classIf("is-optional", active.map(_.exists(id => Family.member(id).worksWith.contains(value.id))))
      on("mouseenter") { _ => hovered.set(Some(value.id)) }
      on("mouseleave") { _ => if (hovered.get.contains(value.id)) hovered.set(None) }
      on("focus") { _ => hovered.set(Some(value.id)) }
      on("blur") { _ => if (hovered.get.contains(value.id)) hovered.set(None) }
      onClick { event =>
        val fromLink = event.raw.asInstanceOf[dom.Event].target match {
          case el: dom.Element => el.closest("a") != null
          case _               => false
        }
        if (!fromLink) {
          if (pinned.get.contains(value.id)) pinned.set(None)
          else pinned.set(Some(value.id))
        }
      }
      on("keydown") { event =>
        val raw = event.raw.asInstanceOf[dom.KeyboardEvent]
        if (raw.key == " " || raw.key == "Enter") {
          val fromLink = raw.target match {
            case el: dom.Element => el.closest("a") != null
            case _               => false
          }
          if (!fromLink) {
            raw.preventDefault()
            if (pinned.get.contains(value.id)) pinned.set(None)
            else pinned.set(Some(value.id))
          }
        } else if (raw.key == "Escape" && pinned.get.isDefined) {
          pinned.set(None)
        }
      }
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
      if (member.buildsOn.isEmpty) s"${member.name} has zero dependencies within the family."
      else s"${member.name} builds on ${names(member.buildsOn)}."
    if (member.worksWith.isEmpty) core else s"$core Optional modules integrate with ${names(member.worksWith)}."
  }
}
