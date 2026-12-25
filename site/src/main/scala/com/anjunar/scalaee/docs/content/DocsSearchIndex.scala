package com.anjunar.scalaee.docs.content

import java.util.concurrent.ConcurrentHashMap
import scala.collection.mutable

/** A part of a page the search answers with: the page's lead below its title (no anchor), or one of its sections.
  *
  * @param order   the page's place in reading order
  * @param anchor  the section's anchor on the page, as the page's view makes it; empty for the lead
  * @param heading the section's heading as text; empty for the lead
  * @param text    what the part says, as plain text; code is in it as it is written
  */
final case class SearchEntry(page: DocPage, order: Int, anchor: String, heading: String, text: String) {
  private[content] val lowerTitle: String   = DocsSearchIndex.lower(page.title + " " + page.label)
  private[content] val lowerHeading: String = DocsSearchIndex.lower(heading)
  private[content] val lowerText: String    = DocsSearchIndex.lower(text)

  /** The page's path with the section's anchor. */
  def target: String = if (anchor.isEmpty) page.path else s"${page.path}#$anchor"
}

/** An answer of the search.
  *
  * @param excerpt a piece of the part's text in runs, each with whether it is one of the words searched for
  */
final case class SearchHit(entry: SearchEntry, score: Int, excerpt: Vector[(String, Boolean)])

/** Every page of a language, cut at its headings, for a search in the browser: the pages are in the program already,
  * so nothing is loaded and no server is asked. A part answers when it has every word of the question, in its page's
  * title, its heading or its text; a word in a title weighs more than one in a heading, and that more than one in the
  * text.
  */
final class DocsSearchIndex(pages: Vector[DocPage]) {

  val entries: Vector[SearchEntry] = pages.zipWithIndex.flatMap(DocsSearchIndex.entriesOf)

  /** The parts that answer `query`, the best first; at most three of one page. */
  def search(query: String, limit: Int = 24): Vector[SearchHit] = {
    val words = DocsSearchIndex.lower(query).split("\\s+").toVector.filter(_.nonEmpty).distinct.take(6)
    if (words.isEmpty) Vector.empty
    else {
      val scored = entries.flatMap(entry => DocsSearchIndex.score(entry, words).map(entry -> _))
      val ranked = scored.sortBy { case (entry, score) => (-score, entry.order) }
      val taken  = mutable.Map.empty[String, Int]
      ranked.iterator
        .filter { case (entry, _) =>
          val count = taken.getOrElse(entry.page.path, 0)
          taken(entry.page.path) = count + 1
          count < 3
        }
        .take(limit)
        .map { case (entry, score) => SearchHit(entry, score, DocsSearchIndex.excerpt(entry, words)) }
        .toVector
    }
  }
}

object DocsSearchIndex {

  private val indexes = new ConcurrentHashMap[String, DocsSearchIndex]

  /** The index of a language's pages, made when it is first asked for. */
  def of(locale: String): DocsSearchIndex =
    indexes.computeIfAbsent(DocsCatalog.languageOf(locale), language => new DocsSearchIndex(DocsCatalog.pages(language)))

  /** Lower case, character by character, so that a place in the result is the same place in the text. Unlike `toLowerCase`
    * it does not ask for the machine's language, in which an I may have another small letter.
    */
  private[docs] def lower(text: String): String = text.map(_.toLower)

  // ---- reading a page -------------------------------------------------------------------------------------------

  private val Fence     = """^\s{0,3}(`{3,}|~{3,})\s*(.*)$""".r
  private val Heading   = """^\s{0,3}(#{1,6})\s+(.+?)\s*#*\s*$""".r
  private val TableRule = """^\|?[\s:|-]+\|[\s:|-]*$""".r
  private val Marker    = """^(?:[-*+]|\d+[.)])\s+""".r
  private val LiveExample = """^\[.+\]\(\S+ "component: .+"\)$""".r
  private val Alert     = """^\[![A-Z]+\]\s*""".r

  /** A page's parts: its lead, then one part for each heading. The anchors are the ones `DocDocument` gives. */
  def entriesOf(page: DocPage, order: Int): Vector[SearchEntry] = {
    val out     = Vector.newBuilder[SearchEntry]
    val used    = mutable.Map.empty[String, Int]
    val text    = new StringBuilder
    var anchor  = ""
    var heading = ""
    var fence   = Option.empty[String] // the marks that opened the code block being read
    var shown   = true                 // false inside a folded block: the imports of a page's examples

    def close(): Unit = {
      val body = text.toString.replaceAll("\\s+", " ").trim
      if (anchor.isEmpty || heading.nonEmpty) out += SearchEntry(page, order, anchor, heading, body)
      text.clear()
    }

    page.source.linesIterator.foreach { line =>
      fence match {
        case Some(marks) =>
          val trimmed = line.trim
          if (trimmed.length >= marks.length && trimmed.forall(_ == marks.head)) fence = None
          else if (shown) text.append(trimmed).append(' ')
        case None =>
          line match {
            case Fence(marks, info) =>
              fence = Some(marks)
              shown = !info.split("\\s+").contains("fold")
            case Heading(_, title) =>
              close()
              heading = plain(title)
              val base  = slug(heading)
              val count = used.getOrElse(base, 0)
              used(base) = count + 1
              anchor = if (count == 0) base else s"$base-$count"
            case LiveExample() => ()
            case other         => text.append(prose(other)).append(' ')
          }
      }
    }
    close()
    out.result()
  }

  /** A heading's anchor, as GitHub makes it, so that a link to a section works there and here: lower case, a hyphen for
    * a space, no other punctuation.
    */
  def slug(text: String): String =
    lower(text).collect {
      case ' '                                                     => '-'
      case char if char.isLetterOrDigit || char == '-' || char == '_' => char
    }

  /** A line of a paragraph, a list, a quote or a table as the text it shows. */
  private def prose(line: String): String = {
    val trimmed = line.trim
    if (trimmed.isEmpty || TableRule.matches(trimmed)) ""
    else {
      val unquoted = Alert.replaceFirstIn(trimmed.dropWhile(_ == '>').trim, "")
      plain(Marker.replaceFirstIn(unquoted, "").replace('|', ' '))
    }
  }

  /** Inline Markdown as the text it shows: code as it is written, a link as its text, no marks of emphasis. */
  def plain(text: String): String = {
    val out = new StringBuilder
    var at  = 0
    def letter(index: Int): Boolean = index >= 0 && index < text.length && text.charAt(index).isLetterOrDigit
    while (at < text.length) {
      text.charAt(at) match {
        case '`' =>
          val marks = text.indexWhere(_ != '`', at) match {
            case -1  => text.length - at
            case end => end - at
          }
          val close = text.indexOf("`" * marks, at + marks)
          if (close < 0) at += marks
          else {
            out.append(text.substring(at + marks, close).trim)
            at = close + marks
          }
        case '\\' if at + 1 < text.length =>
          out.append(text.charAt(at + 1))
          at += 2
        case '!' if at + 1 < text.length && text.charAt(at + 1) == '[' => at += 1
        case '[' =>
          val close = text.indexOf(']', at)
          if (close > at && close + 1 < text.length && text.charAt(close + 1) == '(') {
            val end = text.indexOf(')', close)
            out.append(plain(text.substring(at + 1, close)))
            at = if (end < 0) text.length else end + 1
          } else {
            out.append('[')
            at += 1
          }
        case '*'                                             => at += 1
        case '_' if !(letter(at - 1) && letter(at + 1))      => at += 1
        case other =>
          out.append(other)
          at += 1
      }
    }
    out.toString.trim
  }

  // ---- answering ------------------------------------------------------------------------------------------------

  /** How `word` stands in `text`: 0 not at all, 1 inside a word, 2 at a word's start, 3 as a whole word. */
  private def standing(text: String, word: String): Int = {
    var best = 0
    var at   = text.indexOf(word)
    var seen = 0
    while (at >= 0 && best < 3 && seen < 8) {
      val starts = at == 0 || !text.charAt(at - 1).isLetterOrDigit
      val ends   = at + word.length == text.length || !text.charAt(at + word.length).isLetterOrDigit
      best = math.max(best, if (starts && ends) 3 else if (starts) 2 else 1)
      seen += 1
      at = text.indexOf(word, at + 1)
    }
    best
  }

  /** How often `word` is in `text`, up to eight times. */
  private def count(text: String, word: String): Int =
    Iterator.iterate(text.indexOf(word))(at => text.indexOf(word, at + word.length)).takeWhile(_ >= 0).take(8).size

  /** The weight of a part for these words; none unless it has every one of them. A page's title counts in full for
    * its lead only: the title alone answers with the page, not with each of its sections.
    */
  private[content] def score(entry: SearchEntry, words: Vector[String]): Option[Int] = {
    val lead  = entry.anchor.isEmpty
    var total = 0
    var own   = false // a word stands in the part's own heading or text
    val every = words.forall { word =>
      val title = standing(entry.lowerTitle, word)
      val head  = standing(entry.lowerHeading, word)
      val body  = standing(entry.lowerText, word)
      total += (if (lead) Array(0, 60, 90, 120)(title) else if (title > 0) 6 else 0)
      total += Array(0, 35, 50, 70)(head)
      total += Array(0, 8, 12, 14)(body)
      if (body > 1) total += 2 * count(entry.lowerText, word)
      if (head > 0 || body > 0) own = true
      title > 0 || head > 0 || body > 0
    }
    if (!every || (!lead && !own)) None
    else {
      val phrase = words.mkString(" ")
      // The page that is called what the reader asks for.
      if (lead && (lower(entry.page.title) == phrase || lower(entry.page.label) == phrase)) total += 120
      if (words.size > 1) {
        if (lead && entry.lowerTitle.contains(phrase)) total += 150
        if (entry.lowerHeading.contains(phrase)) total += 80
        if (entry.lowerText.contains(phrase)) total += 25
      }
      Some(total + (if (lead) 4 else 0))
    }
  }

  /** A piece of the part's text around the first of the words, with the words marked. */
  private[content] def excerpt(entry: SearchEntry, words: Vector[String]): Vector[(String, Boolean)] = {
    val text  = entry.text
    val lower = entry.lowerText
    if (text.isEmpty) Vector.empty
    else {
      val first = words.map(lower.indexOf(_)).filter(_ >= 0).minOption
      var from  = first.map(index => math.max(0, index - 56)).getOrElse(0)
      if (from > 0) from = lower.indexOf(' ', from) match {
        case -1    => from
        case space => if (space < first.getOrElse(0)) space + 1 else from
      }
      var to = math.min(text.length, from + 168)
      if (to < text.length) to = lower.lastIndexOf(' ', to) match {
        case space if space > from + 80 => space
        case _                          => to
      }
      val marked = new Array[Boolean](to - from)
      words.foreach { word =>
        var at = lower.indexOf(word, from)
        while (at >= 0 && at + word.length <= to) {
          (at until at + word.length).foreach(index => marked(index - from) = true)
          at = lower.indexOf(word, at + word.length)
        }
      }
      val runs  = Vector.newBuilder[(String, Boolean)]
      var start = 0
      (1 to marked.length).foreach { index =>
        if (index == marked.length || marked(index) != marked(start)) {
          runs += ((text.substring(from + start, from + index), marked(start)))
          start = index
        }
      }
      val pieces = runs.result()
      (if (from > 0) Vector(("… ", false)) else Vector.empty) ++ pieces ++
        (if (to < text.length) Vector((" …", false)) else Vector.empty)
    }
  }
}
