import java.io.File
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.Files

import scala.collection.mutable

/** The documentation's sources as the build reads them: `content/<locale>/SUMMARY.md` names the pages in their order,
  * every page is a Markdown file, and a code block that names a file of `examples/` shows that file's text.
  *
  *   - `SUMMARY.md` is the navigation's tree. A `## Title` opens an area (a tab of the site), a list item with a link
  *     is a page, a list item without one is a group's label, and what is indented below an item belongs to it: the
  *     pages of a guide below the guide's own page, the pages of a group below its label.
  *   - A page's title is its first `# heading`, its summary the paragraph below it.
  *   - A fence whose info string carries `src=<path>#<label>` is a snippet: its body is the lines between the two marker
  *     lines `// #<label>` of `examples/<path>` (the whole file without marker lines where no label is given).
  *     `sync` writes the bodies into the pages, so that a page reads the same on GitHub; `check` refuses a page whose
  *     body differs from the file, a Scala or sbt block that names no file, a link to a page or heading that does not
  *     exist, and a page `SUMMARY.md` does not list.
  *   - `generate` writes the pages as Scala for the site, with the snippets as the files have them now.
  */
object DocsContent {

  final case class Entry(label: String, file: String)

  /** An entry of the navigation: a page, or a label (no file) that groups the entries below it. */
  final case class Node(label: String, file: Option[String], children: Vector[Node]) {
    def entries: Vector[Entry] = file.map(Entry(label, _)).toVector ++ children.flatMap(_.entries)
  }

  /** An area of the documentation: its entries as a tree, `entries` its pages in reading order. */
  final case class Section(title: String, nodes: Vector[Node]) {
    def entries: Vector[Entry] = nodes.flatMap(_.entries)
  }
  final case class Problem(file: String, line: Int, message: String) {
    override def toString: String = s"$file:$line: $message"
  }
  final case class Page(file: String, label: String, title: String, summary: String, body: String, headings: Vector[String])
  final case class Locale(code: String, sections: Vector[Section], pages: Vector[Page])
  final case class Result(locales: Vector[Locale], problems: Vector[Problem], stale: Vector[(File, String)])

  private val Checked = Set("scala", "sbt")

  // ---- files ----------------------------------------------------------------------------------------------------

  private def read(file: File): String =
    new String(Files.readAllBytes(file.toPath), UTF_8).replace("\r\n", "\n")

  private def markdownFiles(dir: File, prefix: String = ""): Vector[String] = {
    val children = Option(dir.listFiles()).map(_.toVector).getOrElse(Vector.empty).sortBy(_.getName)
    children.flatMap { child =>
      if (child.isDirectory) markdownFiles(child, prefix + child.getName + "/")
      else if (child.getName.endsWith(".md") && child.getName != "SUMMARY.md") Vector(prefix + child.getName)
      else Vector.empty
    }
  }

  /** `index.md` is `/`, `start/index.md` is `/start`, `start/quickstart.md` is `/start/quickstart`. */
  def pathOf(file: String): String = {
    val bare = file.stripSuffix(".md")
    if (bare == "index") "/" else "/" + bare.stripSuffix("/index")
  }

  // ---- SUMMARY.md -----------------------------------------------------------------------------------------------

  private val SectionLine = """^##\s+(.+?)\s*$""".r
  private val ItemLine    = """^(\s*)[-*]\s+(.+?)\s*$""".r
  private val PageItem    = """^\[(.+?)\]\((.+?)\)$""".r

  /** An entry while its children are still being read. */
  private final class Open(val indent: Int, val label: String, val file: Option[String], val line: Int) {
    val children: mutable.ArrayBuffer[Open] = mutable.ArrayBuffer.empty
    def node: Node = Node(label, file, children.toVector.map(_.node))
  }

  /** The tree of `SUMMARY.md`: an item belongs to the nearest item above it that is indented less. */
  private def summary(text: String, name: String, problems: mutable.Buffer[Problem]): Vector[Section] = {
    val sections = mutable.ArrayBuffer.empty[(String, mutable.ArrayBuffer[Open])]
    var open     = List.empty[Open] // the entries an item may still belong to, the innermost first
    text.split("\n", -1).zipWithIndex.foreach { case (line, index) =>
      line match {
        case SectionLine(title) =>
          sections += ((title, mutable.ArrayBuffer.empty[Open]))
          open = Nil
        case ItemLine(space, item) =>
          if (sections.isEmpty) sections += (("", mutable.ArrayBuffer.empty[Open]))
          val indent = space.replace("\t", "    ").length
          val entry = item match {
            case PageItem(label, file) => new Open(indent, label, Some(file), index + 1)
            case label =>
              if (label.contains("](") || label.startsWith("["))
                problems += Problem(name, index + 1, s"neither a page (- [Label](file.md)) nor a group's label (- Label): $label")
              new Open(indent, label, None, index + 1)
          }
          open = open.dropWhile(_.indent >= indent)
          open.headOption match {
            case Some(parent) => parent.children += entry
            case None         => sections.last._2 += entry
          }
          open = entry :: open
        case other if other.trim.isEmpty || other.startsWith("# ") => ()
        case other =>
          problems += Problem(
            name,
            index + 1,
            s"neither an area (## Title) nor a page (- [Label](file.md)) nor a group's label (- Label): $other"
          )
      }
    }
    def check(entry: Open): Unit = {
      if (entry.file.isEmpty && entry.children.isEmpty)
        problems += Problem(name, entry.line, s"the group '${entry.label}' has no pages: list them below it, indented")
      entry.children.foreach(check)
    }
    sections.foreach(_._2.foreach(check))
    sections.toVector.map { case (title, nodes) => Section(title, nodes.toVector.map(_.node)) }
  }

  // ---- snippets -------------------------------------------------------------------------------------------------

  private val Marker = """^\s*(?://|#|<!--)\s*#([A-Za-z0-9_-]+)\s*(?:-->)?\s*$""".r

  /** The text `reference` names: `path` or `path#label`, relative to `examples`. */
  def snippet(examples: File, reference: String): Either[String, String] = {
    val (path, label) = reference.indexOf('#') match {
      case -1    => (reference, None)
      case index => (reference.substring(0, index), Some(reference.substring(index + 1)))
    }
    val file = new File(examples, path)
    if (!file.isFile) Left(s"no file examples/$path")
    else {
      val lines    = read(file).split("\n", -1).toVector
      val selected = label match {
        case None => Right(lines.filter(line => Marker.findFirstIn(line).isEmpty))
        case Some(name) =>
          val marks = lines.zipWithIndex.collect { case (Marker(found), index) if found == name => index }
          if (marks.size != 2) Left(s"examples/$path has ${marks.size} lines '#$name', a snippet needs two")
          else Right(lines.slice(marks(0) + 1, marks(1)).filter(line => Marker.findFirstIn(line).isEmpty))
      }
      selected.map { chosen =>
        val trimmed = chosen.dropWhile(_.trim.isEmpty).reverse.dropWhile(_.trim.isEmpty).reverse
        val indent  = trimmed.filter(_.trim.nonEmpty).map(_.takeWhile(_ == ' ').length).minOption.getOrElse(0)
        trimmed.map(line => if (line.length >= indent) line.substring(indent) else line.trim).mkString("\n")
      }
    }
  }

  // ---- pages ----------------------------------------------------------------------------------------------------

  private val FenceOpen = """^(\s*)(`{3,}|~{3,})\s*(.*?)\s*$""".r
  private val Heading   = """^(#{1,6})\s+(.+?)\s*#*\s*$""".r
  private val LinkTo    = """\[[^\]]*\]\(([^)\s]+)(?:\s+"[^"]*")?\)""".r

  /** A heading's anchor, as the site makes it: lower case, letters and digits, everything else one hyphen. */
  def slug(text: String): String =
    plain(text).toLowerCase.replaceAll("[^a-z0-9]+", "-").stripPrefix("-").stripSuffix("-")

  /** Inline Markdown as the text it shows. */
  def plain(text: String): String =
    text
      .replaceAll("""!?\[([^\]]*)\]\([^)]*\)""", "$1")
      .replaceAll("""`([^`]*)`""", "$1")
      .replaceAll("""(\*\*|__)(.+?)\1""", "$2")
      .replaceAll("""(\*|_)(.+?)\1""", "$2")
      .trim

  private final case class Parsed(text: String, page: Page, links: Vector[(Int, String)], changed: Boolean)

  /** Reads one page: resolves its snippets, and notes its title, summary, headings and links. */
  private def page(file: String, label: String, source: String, examples: File, problems: mutable.Buffer[Problem]): Parsed = {
    val lines    = source.split("\n", -1).toVector
    val out      = mutable.ArrayBuffer.empty[String]
    val headings = mutable.ArrayBuffer.empty[String]
    val links    = mutable.ArrayBuffer.empty[(Int, String)]
    var title    = Option.empty[String]
    var summary  = Option.empty[String]
    var lead     = Option.empty[mutable.ArrayBuffer[String]]
    var changed  = false
    var index    = 0

    def closeLead(): Unit = lead.foreach { collected =>
      if (summary.isEmpty && collected.nonEmpty) summary = Some(plain(collected.mkString(" ")))
      lead = None
    }

    while (index < lines.length) {
      val line = lines(index)
      line match {
        case FenceOpen(indent, fence, info) =>
          closeLead()
          val words    = info.split("\\s+").filter(_.nonEmpty).toVector
          val language = words.headOption.filterNot(_.contains("=")).getOrElse("")
          val named    = words.collectFirst { case word if word.startsWith("src=") => word.stripPrefix("src=") }
          var end      = index + 1
          def closes(candidate: String): Boolean = {
            val trimmed = candidate.trim
            trimmed.length >= fence.length && trimmed.forall(_ == fence.head)
          }
          while (end < lines.length && !closes(lines(end))) end += 1
          if (end >= lines.length) problems += Problem(file, index + 1, "this code block is never closed")
          val body = lines.slice(index + 1, math.min(end, lines.length))
          out += line
          named match {
            case Some(reference) =>
              snippet(examples, reference) match {
                case Right(text) =>
                  val wanted = text.split("\n", -1).toVector.map(l => if (l.isEmpty) l else indent + l)
                  if (wanted != body) changed = true
                  out ++= wanted
                case Left(message) =>
                  problems += Problem(file, index + 1, message)
                  out ++= body
              }
            case None =>
              if (Checked.contains(language.toLowerCase))
                problems += Problem(
                  file,
                  index + 1,
                  s"a $language block shows code of examples/: name its file, ```$language src=<path>#<label>"
                )
              out ++= body
          }
          if (end < lines.length) out += lines(end)
          index = end + 1

        case Heading(marks, text) =>
          closeLead()
          if (marks.length == 1) {
            if (title.isEmpty) { title = Some(plain(text)); lead = Some(mutable.ArrayBuffer.empty) }
            else problems += Problem(file, index + 1, "a page has one title (# heading); this is a second one")
          } else headings += slug(text)
          out += line
          index += 1

        case other =>
          lead.foreach { collected =>
            if (other.trim.isEmpty) { if (collected.nonEmpty) closeLead() }
            else collected += other.trim
          }
          LinkTo.findAllMatchIn(other.replaceAll("`[^`]*`", "")).foreach(found => links += ((index + 1, found.group(1))))
          out += other
          index += 1
      }
    }
    closeLead()

    if (title.isEmpty) problems += Problem(file, 1, "a page starts with its title: # Title")
    if (summary.isEmpty) problems += Problem(file, 1, "a page has a summary: one paragraph below its title")
    val text       = out.mkString("\n")
    val titleIndex = out.indexWhere(l => Heading.findFirstIn(l).exists(_.startsWith("# ")))
    val body       = (if (titleIndex >= 0) out.drop(titleIndex + 1) else out).mkString("\n").trim
    Parsed(
      text,
      Page(file, label, title.getOrElse(file), summary.getOrElse(""), body, headings.toVector),
      links.toVector,
      changed
    )
  }

  private def resolveLink(from: String, target: String): String = {
    val base  = from.split("/").toVector.dropRight(1)
    val parts = target.split("/").toVector
    parts.foldLeft(base) {
      case (acc, "." | "") => acc
      case (acc, "..")     => acc.dropRight(1)
      case (acc, part)     => acc :+ part
    }.mkString("/")
  }

  /** Reads `content`: every locale's summary and pages, with what is wrong and which files `sync` would change. */
  def load(content: File, examples: File): Result = {
    val problems = mutable.ArrayBuffer.empty[Problem]
    val stale    = mutable.ArrayBuffer.empty[(File, String)]
    val locales  = Option(content.listFiles()).map(_.toVector).getOrElse(Vector.empty).filter(_.isDirectory).sortBy(_.getName)
    if (locales.isEmpty) problems += Problem(content.getName, 1, "no locale directory, such as content/en")

    val loaded = locales.map { dir =>
      val code        = dir.getName
      def name(file: String) = s"content/$code/$file"
      val summaryFile = new File(dir, "SUMMARY.md")
      val sections =
        if (summaryFile.isFile) summary(read(summaryFile), name("SUMMARY.md"), problems)
        else { problems += Problem(name("SUMMARY.md"), 1, "missing: it names the pages in their order"); Vector.empty }
      val entries = sections.flatMap(_.entries)
      val files   = markdownFiles(dir)
      entries.groupBy(_.file).filter(_._2.size > 1).keys.foreach(f => problems += Problem(name("SUMMARY.md"), 1, s"$f is listed twice"))
      files.filterNot(f => entries.exists(_.file == f)).foreach(f => problems += Problem(name(f), 1, "not listed in SUMMARY.md"))

      val parsed = entries.distinctBy(_.file).flatMap { entry =>
        val file = new File(dir, entry.file)
        if (!file.isFile) { problems += Problem(name("SUMMARY.md"), 1, s"${entry.file} does not exist"); None }
        else {
          val source = read(file)
          val result = page(name(entry.file), entry.label, source, examples, problems)
          if (result.changed) stale += ((file, result.text))
          Some(entry.file -> result)
        }
      }
      val byFile = parsed.toMap
      parsed.foreach { case (file, result) =>
        result.links.foreach { case (line, target) =>
          if (!target.matches("^[a-z][a-z0-9+.-]*:.*") && !target.startsWith("/")) {
            val (path, fragment) = target.indexOf('#') match {
              case -1 => (target, None)
              case at => (target.substring(0, at), Some(target.substring(at + 1)))
            }
            val resolved = if (path.isEmpty) file else resolveLink(file, path)
            byFile.get(resolved) match {
              case None if path.endsWith(".md") => problems += Problem(name(file), line, s"link to $target: no page $resolved")
              case None                         => problems += Problem(name(file), line, s"link to $target: pages are linked as files, such as quickstart.md")
              case Some(other) =>
                fragment.filterNot(other.page.headings.contains).foreach { missing =>
                  problems += Problem(name(file), line, s"link to $target: $resolved has no heading with the anchor #$missing")
                }
            }
          }
        }
      }
      Locale(code, sections, parsed.map { case (file, result) => result.page.copy(file = file) })
    }
    Result(loaded, problems.toVector, stale.toVector)
  }

  /** Writes the snippets into the pages that differ; the files written. */
  def sync(content: File, examples: File): Vector[File] = {
    val result = load(content, examples)
    result.stale.foreach { case (file, text) => Files.write(file.toPath, text.getBytes(UTF_8)) }
    result.stale.map(_._1)
  }

  // ---- generated Scala ------------------------------------------------------------------------------------------

  private def literal(text: String): String = {
    val out = new StringBuilder("\"")
    text.foreach {
      case '"'  => out.append("\\\"")
      case '\\' => out.append("\\\\")
      case '\n' => out.append("\\n")
      case '\t' => out.append("\\t")
      case '\r' => ()
      case char if char < ' ' || char > '~' => out.append(f"\\u${char.toInt}%04x")
      case char => out.append(char)
    }
    out.append('"').toString
  }

  /** Long texts in pieces: a string constant of a class file holds 65,535 bytes at most. */
  private def text(value: String): String =
    if (value.length <= 8000) literal(value)
    else value.grouped(8000).map(literal).mkString("Seq(\n      ", ",\n      ", "\n    ).mkString")

  def generate(result: Result, version: String, pkg: String): String = {
    val out = new StringBuilder
    out.append(s"package $pkg\n\n")
    out.append("// Generated from content/ by the build (project/DocsContent.scala). Do not edit.\n\n")
    out.append("private[content] object GeneratedContent {\n\n")
    out.append(s"  val version: String = ${literal(version)}\n\n")
    result.locales.foreach { locale =>
      locale.pages.zipWithIndex.foreach { case (page, index) =>
        out.append(s"  private def ${locale.code}$index: DocPage = DocPage(\n")
        out.append(s"    locale = ${literal(locale.code)},\n")
        out.append(s"    file = ${literal(page.file)},\n")
        out.append(s"    path = ${literal(pathOf(page.file))},\n")
        out.append(s"    label = ${literal(page.label)},\n")
        out.append(s"    title = ${literal(page.title)},\n")
        out.append(s"    summary = ${literal(page.summary)},\n")
        out.append(s"    source = ${text(page.body)}\n")
        out.append("  )\n\n")
      }
    }
    def node(entry: Node, indent: String): String = {
      val path = entry.file.map(file => s"Some(${literal(pathOf(file))})").getOrElse("None")
      if (entry.children.isEmpty) s"${indent}DocNode(${literal(entry.label)}, $path)"
      else {
        val below = entry.children.map(node(_, indent + "  ")).mkString(",\n")
        s"${indent}DocNode(${literal(entry.label)}, $path, Vector(\n$below\n$indent))"
      }
    }
    out.append("  val locales: Vector[DocLocale] = Vector(\n")
    out.append(result.locales.map { locale =>
      val sections = locale.sections.map { section =>
        val nodes = section.nodes.map(node(_, "          ")).mkString(",\n")
        s"        DocSection(${literal(section.title)}, Vector(\n$nodes\n        ))"
      }.mkString(",\n")
      val pages = locale.pages.indices.map(index => s"${locale.code}$index").mkString(", ")
      s"    DocLocale(\n      ${literal(locale.code)},\n      Vector(\n$sections\n      ),\n      Vector($pages)\n    )"
    }.mkString(",\n"))
    out.append("\n  )\n}\n")
    out.toString
  }
}
