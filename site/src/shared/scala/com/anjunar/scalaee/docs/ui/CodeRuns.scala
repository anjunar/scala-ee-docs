package com.anjunar.scalaee.docs.ui

import ember.editor.codehighlighting.{HighlightLanguages, HighlightLimits, LexedText}

/** Code in its colours, from Ember's grammars. */
object CodeRuns {
  private val limits = HighlightLimits.default

  /** The code in runs of one colour: a token's class (empty for plain text) and its text. */
  def of(code: String, language: String): Vector[(String, String)] = {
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
