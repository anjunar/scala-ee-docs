package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.{DocPage, DocsCatalog}
import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.Anchor.{anchor, href, href_=}
import com.anjunar.scalaee.ui.html.AttributeDsl
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaControls, ariaControls_=, ariaExpanded, ariaExpanded_=, ariaLabel, ariaLabel_=, id, id_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.{DocumentHead, ElementComponent, HeadEntry}
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Nav.nav
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import org.scalajs.dom

import scala.scalajs.js

/** One page of the documentation: the way to it (its area, its guide, its group), its title, its text, the headings of
  * the page beside it with the one being read marked, and the pages before and after it. While it is shown, the
  * document's title and description are the page's.
  */
final class DocPageView(page: DocPage, mount: DocsMount, siteName: String = "Scala EE") extends ElementComponent {
  val tagName = "article"

  private val document = DocDocument.parse(page.source)
  private val locale   = page.locale
  private val entries  = document.outline.filter(entry => entry.level == 2 || entry.level == 3)
  private val minutes  = DocPageView.readingMinutes(page.source)

  /** The anchor of the heading being read; empty above the first one. */
  private val reading = Property("")

  /** Whether the headings are unfolded where they stand above the text, on a narrow screen. */
  private val unfolded = Property(false)

  override def compose(): Unit = {
    DocumentHead.current(using this).filter(_ => mount.ownsHead).foreach { head =>
      val title = if (page.path == "/") s"$siteName: ${page.title}" else s"${page.title} · $siteName"
      head.bind(HeadEntry.title(title), HeadEntry.meta("description", page.summary))(using this)
    }
    val place           = DocsCatalog.place(page.path, locale)
    val (before, after) = DocsCatalog.neighbours(page.path)
    // The way to the page: its area's first page, then the entries above it. A group is a label and leads nowhere.
    val way = place.filter(_.section.title.nonEmpty).toVector.flatMap { found =>
      (found.section.title, found.section.paths.headOption.filter(_ != page.path)) +:
        found.way.map(node => (node.label, node.path))
    }
    val isHome = page.path == "/"

    render(this) {
      classes = if (isHome) Seq("doc-page", "doc-page--home") else Seq("doc-page")
      tag("header") {
        classes = "doc-page__header"
        if (isHome) {
          paragraph {
            classes = "doc-eyebrow"
            text("Scala 3 · JVM · GraalVM Native · Node.js · Browser") {}
          }
        } else if (way.nonEmpty || minutes >= 2) {
          div {
            classes = "doc-page__topline"
            if (way.nonEmpty)
              nav {
                classes = "doc-crumbs"
                ariaLabel = DocsMessages.whereYouAre
                tag("ol") {
                  way.foreach { (label, target) =>
                    li {
                      target match {
                        case Some(path) =>
                          routerLink(mount.href(path), activeClass = "is-within") { text(label) {} }
                        case None => span { text(label) {} }
                      }
                    }
                  }
                }
              }
            if (minutes >= 2)
              span {
                classes = "doc-meta"
                text(s"$minutes min read") {}
              }
          }
        }
        heading(1) { text(page.title) {} }
      }
      div {
        classes = "doc-page__columns"
        if (entries.size > 1)
          nav {
            classes = "doc-toc"
            classIf("is-unfolded", unfolded)
            ariaLabel = DocsMessages.onThisPage
            button(DocsMessages.onThisPage) {
              buttonType("button")
              classes = "doc-toc__title"
              ariaControls = "doc-toc-entries"
              ariaExpanded = unfolded
              onClick(_ => unfolded.set(!unfolded.get))
            }
            ul {
              id = "doc-toc-entries"
              entries.foreach { entry =>
                li {
                  classes = s"doc-toc__entry doc-toc__entry--${entry.level}"
                  anchor() {
                    href = s"#${entry.anchor}"
                    classIf("is-reading", reading.map(_ == entry.anchor))
                    AttributeDsl.setAttribute("aria-current", reading.map(now => if (now == entry.anchor) "true" else "false"))
                    onClick(_ => unfolded.set(false))
                    text(entry.title) {}
                  }
                }
              }
            }
          }
        child(new MarkdownView(document, page, mount)) {}
      }
      if (before.nonEmpty || after.nonEmpty)
        nav {
          classes = "doc-pager"
          ariaLabel = DocsMessages.pagination
          Seq((before, DocsMessages.previous, "previous"), (after, DocsMessages.next, "next")).foreach { (path, direction, kind) =>
            path.flatMap(DocsCatalog.page(_, locale)).foreach { target =>
              // A neighbour in another guide or area says where it leads.
              val there = DocsCatalog.place(target.path, locale)
              val name  = there.flatMap(found => found.book.map(_.label).orElse(Some(found.section.title))).filter(_.nonEmpty)
              val here  = place.flatMap(found => found.book.map(_.label).orElse(Some(found.section.title)))
              routerLink(mount.href(target.path), activeClass = "is-current") {
                classes = Seq("doc-pager__link", s"doc-pager__link--$kind")
                span {
                  classes = "doc-pager__direction"
                  text(direction) {}
                }
                span { classes = "doc-pager__title"; text(target.title) {} }
                name.filter(found => !here.contains(found) && found != target.title).foreach { found =>
                  span { classes = "doc-pager__place"; text(found) {} }
                }
              }
            }
          }
        }
    }
  }

  override def afterCompose(): Unit =
    if (Rendering.isBrowser(using this)) Rendering.afterHydration(if (!isDisposed) own(followReading()))(using this)

  /** Marks the heading the reader is at and updates the subtle reading-progress hairline (`--doc-progress`). */
  private def followReading(): Subscription = {
    var frame = Option.empty[Int]
    val root     = dom.document.documentElement
    val rootHtml = root.asInstanceOf[dom.HTMLElement]
    def now(): Unit = {
      frame = None
      val scrollable = root.scrollHeight - dom.window.innerHeight
      val ratio      = if (scrollable > 180) math.max(0.0, math.min(1.0, dom.window.pageYOffset / scrollable)) else 0.0
      rootHtml.style.setProperty("--doc-progress", f"$ratio%.4f")

      if (entries.size > 1) {
        val headings = entries.flatMap(entry => Option(dom.document.getElementById(entry.anchor)).map(entry.anchor -> _))
        headings.headOption.foreach { (_, first) =>
          def pixels(value: String): Double = value.stripSuffix("px").toDoubleOption.getOrElse(0.0)
          val line = pixels(dom.window.getComputedStyle(first).asInstanceOf[js.Dynamic].scrollMarginTop.asInstanceOf[String]) +
            pixels(dom.window.getComputedStyle(root).asInstanceOf[js.Dynamic].scrollPaddingTop.asInstanceOf[String]) + 24
          val end = dom.window.pageYOffset > 0 && dom.window.pageYOffset + dom.window.innerHeight >= root.scrollHeight - 2
          val at  =
            if (end) headings.lastOption
            else headings.takeWhile(_._2.getBoundingClientRect().top <= line).lastOption
          reading.set(at.map(_._1).getOrElse(""))
          for {
            list  <- Option(dom.document.querySelector(".doc-toc"))
            entry <- Option(list.querySelector("a.is-reading"))
            if list.scrollHeight > list.clientHeight + 1
          } {
            val (shown, around) = (entry.getBoundingClientRect(), list.getBoundingClientRect())
            if (shown.top < around.top || shown.bottom > around.bottom)
              list.scrollTop += shown.top - around.top - (around.height - shown.height) / 2
          }
        }
      }
    }
    val moved: js.Function1[dom.Event, Unit] = _ =>
      if (frame.isEmpty) frame = Some(dom.window.requestAnimationFrame(_ => if (!isDisposed) now()))
    dom.window.addEventListener("scroll", moved)
    dom.window.addEventListener("resize", moved)
    moved(null)
    Subscription.onClose {
      frame.foreach(dom.window.cancelAnimationFrame)
      dom.window.removeEventListener("scroll", moved)
      dom.window.removeEventListener("resize", moved)
      rootHtml.style.setProperty("--doc-progress", "0")
    }
  }
}

object DocPageView {

  /** Rough reading-time estimate in minutes: prose at ~220 wpm plus light weight for visible code blocks. */
  def readingMinutes(source: String): Int = {
    var inCode = false
    var words  = 0
    var code   = 0
    source.linesIterator.foreach { line =>
      val trimmed = line.trim
      if (trimmed.startsWith("```")) inCode = !inCode
      else if (inCode) { if (trimmed.nonEmpty) code += 1 }
      else if (trimmed.nonEmpty && !trimmed.startsWith("[") && !trimmed.startsWith("|---"))
        words += trimmed.split("\\s+").length
    }
    val total = words.toDouble / 220.0 + code.toDouble / 45.0
    math.max(1, math.round(total).toInt)
  }
}
