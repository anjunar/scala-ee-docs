package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.property.{Property, Subscription, computed}
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaHidden, ariaHidden_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import ember.editor.codehighlighting.{HighlightLanguages, HighlightLimits, LexedText}
import org.scalajs.dom

import scala.util.{Failure, Success}

/** A block of code: its label (the module and file it comes from, or its language), an optional language badge, a
  * button that copies it with transient confirmation, and syntax colouring from Ember's grammars.
  */
final class CodeBlock(language: String, label: String, code: String) extends ElementComponent {
  val tagName = "figure"

  override def compose(): Unit = {
    val state  = Property(0)
    val labels = Vector(DocsMessages.copy, DocsMessages.copied, DocsMessages.copyFailed)
    val i18n   = environment.i18n
    var active = true
    var timer  = Option.empty[Int]
    def clearTimer(): Unit = {
      timer.foreach(dom.window.clearTimeout)
      timer = None
    }
    own(Subscription.onClose {
      active = false
      clearTimer()
    })

    val showLang = language.nonEmpty && language.toLowerCase != label.toLowerCase && language.toLowerCase != "text"

    render(this) {
      classes = "doc-code"
      tag("figcaption") {
        div {
          classes = "doc-code__meta"
          span { classes = "doc-code__label"; text(label) {} }
          if (showLang) span { classes = "doc-code__lang"; text(language.toLowerCase) {} }
        }
        button(computed { i18n.translate(labels(state())) }) {
          buttonType("button")
          classes = "doc-code__copy"
          classIf("is-copied", state.map(_ == 1))
          classIf("is-failed", state.map(_ == 2))
          onClick { _ =>
            if (Rendering.isBrowser(using this)) {
              try {
                dom.window.navigator.clipboard.writeText(code).toFuture.onComplete {
                  case Success(_) =>
                    if (active) {
                      state.set(1)
                      clearTimer()
                      timer = Some(dom.window.setTimeout(() => if (active) state.set(0), 2200))
                    }
                  case Failure(_) =>
                    if (active) {
                      state.set(2)
                      clearTimer()
                      timer = Some(dom.window.setTimeout(() => if (active) state.set(0), 2600))
                    }
                }(using environment.executionContext)
              } catch { case _: Throwable => state.set(2) }
            }
          }
        }
      }
      tag("pre") {
        tag("code") {
          if (language.nonEmpty) classes = s"language-$language"
          CodeBlock.runs(code, language).foreach { (kind, value) =>
            if (kind.isEmpty) text(value) {}
            else span { classes = kind; text(value) {} }
          }
        }
      }
    }
  }
}

object CodeBlock {
  private val limits = HighlightLimits.default

  /** The code in runs of one colour: a token's class (empty for plain text) and its text. */
  def runs(code: String, language: String): Vector[(String, String)] = {
    val tokens = HighlightLanguages.standard.grammarFor(language) match {
      case Some(grammar) if code.length <= limits.maxChars => LexedText.lex(grammar, code, limits.maxLineChars).tokens
      case _                                               => Vector.empty
    }
    val out = Vector.newBuilder[(String, String)]
    var at  = 0
    tokens.foreach { token =>
      if (token.start >= at && token.end <= code.length && token.end > token.start) {
        if (token.start > at) out += (("", code.substring(at, token.start)))
        out += ((token.kind.className, code.substring(token.start, token.end)))
        at = token.end
      }
    }
    if (at < code.length) out += (("", code.substring(at)))
    out.result()
  }
}
