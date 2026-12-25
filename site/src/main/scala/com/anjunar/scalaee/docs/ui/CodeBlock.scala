package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.DocsSearchIndex.lower
import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text

/** A block of code: its label (the module and file it comes from, or its language), an optional language badge, a
  * button that copies it with transient confirmation, and syntax colouring from Ember's grammars.
  */
final class CodeBlock(language: String, label: String, code: String) extends ElementComponent {
  val tagName = "figure"

  override def compose(): Unit = {
    val badge    = lower(language)
    val showLang = badge.nonEmpty && badge != lower(label) && badge != "text"

    render(this) {
      classes = "doc-code"
      tag("figcaption") {
        div {
          classes = "doc-code__meta"
          span { classes = "doc-code__label"; text(label) {} }
          if (showLang) span { classes = "doc-code__lang"; text(badge) {} }
        }
        BrowserAids.copy()
      }
      tag("pre") {
        tag("code") {
          if (language.nonEmpty) classes = s"language-$language"
          CodeRuns.of(code, language).foreach { (kind, value) =>
            if (kind.isEmpty) text(value) {}
            else span { classes = kind; text(value) {} }
          }
        }
      }
    }
  }
}
