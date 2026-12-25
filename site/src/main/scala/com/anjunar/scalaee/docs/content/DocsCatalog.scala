package com.anjunar.scalaee.docs.content

import java.util.concurrent.ConcurrentHashMap

/** A page as the build read it from `content/<locale>/<file>`.
  *
  * @param path   where the site shows it: `/` for `index.md`, `/start` for `start/index.md`, `/start/quickstart`
  * @param label  its name in the navigation, from `SUMMARY.md`
  * @param source its Markdown below the title
  */
final case class DocPage(
    locale: String,
    file: String,
    path: String,
    label: String,
    title: String,
    summary: String,
    source: String
)

/** An entry of the navigation, as `SUMMARY.md` lists it: a page, or a label that groups the entries below it.
  *
  * @param path     the page it leads to; none for a group's label
  * @param children the entries listed below it: a guide's pages below the guide's own page, a group's below its label
  */
final case class DocNode(label: String, path: Option[String], children: Vector[DocNode] = Vector.empty) {

  /** Every page at or below this entry, in reading order. */
  val paths: Vector[String] = path.toVector ++ children.flatMap(_.paths)

  /** A label without a page of its own. */
  def isGroup: Boolean = path.isEmpty

  /** A page with pages below it: a guide, or a part of one. */
  def isBook: Boolean = path.isDefined && children.nonEmpty
}

/** An area of the documentation, a tab of the site: its entries as a tree. The one without a title holds the start
  * page.
  */
final case class DocSection(title: String, nodes: Vector[DocNode]) {

  /** Every page of the area, in reading order. */
  val paths: Vector[String] = nodes.flatMap(_.paths)
}

final case class DocLocale(code: String, sections: Vector[DocSection], pages: Vector[DocPage])

/** Where a page stands in the navigation.
  *
  * @param area    the index of its area among [[DocsCatalog.sections]]
  * @param section its area
  * @param trail   the entries from the area's own down to the page's, the page's last
  */
final case class DocPlace(area: Int, section: DocSection, trail: Vector[DocNode]) {

  def node: DocNode = trail.last

  /** The guide the page belongs to: the outermost page on the way to it that has pages below it. */
  def book: Option[DocNode] = trail.find(_.isBook)

  /** The entries above the page that say where it is: the pages on the way to it, and the group it stands in. The
    * group a whole guide stands in says nothing about a page inside that guide, and is left out there.
    */
  def way: Vector[DocNode] = {
    val above = trail.dropRight(1)
    above.zipWithIndex.collect { case (node, index) if !node.isGroup || index == above.size - 1 => node }
  }

  /** What the navigation keeps the folds of an entry under: a page's path, a label's place below its parent. The keys
    * of the trail, the outermost first.
    */
  def keys: Vector[String] = DocPlace.keys(area, trail)
}

object DocPlace {

  /** The key the entries directly in an area hang below. */
  def areaKey(area: Int): String = s"area:$area"

  /** An entry's key below the key of its parent. */
  def key(parent: String, node: DocNode): String = node.path.getOrElse(s"$parent/${node.label}")

  def keys(area: Int, trail: Vector[DocNode]): Vector[String] =
    trail.scanLeft(areaKey(area))(key).drop(1)
}

/** What the navigation shows at once: the whole documentation with the entries of each area, one area, or one guide.
  * A guide is a page with pages below it; a page outside of every guide is shown with its area.
  */
enum DocScope {
  case Root
  case Area(area: Int)
  case Book(area: Int, path: String)
}

/** The pages of the documentation. English has every page; another language has the pages translated so far, and
  * answers with the English one where it has none.
  */
object DocsCatalog {

  val DefaultLocale = "en"

  /** The release of the family the pages describe and their examples are built against. */
  val version: String = GeneratedContent.version

  private val locales: Map[String, DocLocale] = GeneratedContent.locales.map(locale => locale.code -> locale).toMap
  private val english: DocLocale              = locales(DefaultLocale)
  private val byPath: Map[String, Map[String, DocPage]] =
    locales.view.mapValues(_.pages.map(page => page.path -> page).toMap).toMap

  /** Every page's path, in reading order. */
  val paths: Vector[String] = english.sections.flatMap(_.paths).distinct

  /** The language that a reader of `locale` gets: this one if any page is translated, English otherwise. */
  def languageOf(locale: String): String = if (locales.contains(locale)) locale else DefaultLocale

  def page(path: String, locale: String = DefaultLocale): Option[DocPage] =
    byPath.get(locale).flatMap(_.get(path)).orElse(byPath(DefaultLocale).get(path))

  /** Every page in reading order, each in `locale` where it is translated. */
  def pages(locale: String = DefaultLocale): Vector[DocPage] = paths.flatMap(page(_, locale))

  /** The navigation: a language's own once it lists every page, the English one until then. */
  def sections(locale: String = DefaultLocale): Vector[DocSection] = navigation(locale).sections

  private def navigation(locale: String): DocLocale =
    locales.get(locale).filter(_.sections.flatMap(_.paths).toSet == paths.toSet).getOrElse(english)

  def sectionOf(path: String, locale: String = DefaultLocale): Option[DocSection] =
    sections(locale).find(_.paths.contains(path))

  /** The areas with a title, each with its index among [[sections]]: the tabs of a site. */
  def areas(locale: String = DefaultLocale): Vector[(Int, DocSection)] =
    sections(locale).zipWithIndex.collect { case (section, index) if section.title.nonEmpty => (index, section) }

  // A language's places are found once: every link of the navigation asks for them, on a server from many threads.
  private val placesOf = new ConcurrentHashMap[String, Map[String, DocPlace]]

  private def places(locale: String): Map[String, DocPlace] =
    placesOf.computeIfAbsent(navigation(locale).code, findPlaces(_))

  private def findPlaces(code: String): Map[String, DocPlace] = {
    val found = Map.newBuilder[String, DocPlace]
    sections(code).zipWithIndex.foreach { (section, area) =>
      def walk(nodes: Vector[DocNode], above: Vector[DocNode]): Unit = nodes.foreach { node =>
        val trail = above :+ node
        node.path.foreach(path => found += path -> DocPlace(area, section, trail))
        walk(node.children, trail)
      }
      walk(section.nodes, Vector.empty)
    }
    found.result()
  }

  /** Where the page at `path` stands in the navigation of `locale`. */
  def place(path: String, locale: String = DefaultLocale): Option[DocPlace] = places(locale).get(path)

  /** What the navigation shows for the page at `path`: its guide, else its area, and everything for the start page and
    * for a path that is no page of the documentation.
    */
  def scopeOf(path: String, locale: String = DefaultLocale): DocScope = place(path, locale) match {
    case Some(found) if found.section.title.nonEmpty =>
      found.book.flatMap(_.path) match {
        case Some(book) => DocScope.Book(found.area, book)
        case None       => DocScope.Area(found.area)
      }
    case _ => DocScope.Root
  }

  /** The scope one step out: a guide's area, unless the guide is all its area has, and everything above an area. */
  def parentOf(scope: DocScope, locale: String = DefaultLocale): Option[DocScope] = scope match {
    case DocScope.Root          => None
    case DocScope.Area(_)       => Some(DocScope.Root)
    case DocScope.Book(area, _) =>
      val alone = sections(locale).lift(area).forall(_.nodes.size < 2)
      Some(if (alone) DocScope.Root else DocScope.Area(area))
  }

  /** The pages before and after `path` in reading order. */
  def neighbours(path: String): (Option[String], Option[String]) = paths.indexOf(path) match {
    case -1    => (None, None)
    case index => (paths.lift(index - 1), paths.lift(index + 1))
  }

  /** The path a link in `file` to `target` leads to: `quickstart.md` beside `start/index.md` is `/start/quickstart`. */
  def pathOf(file: String, target: String): String = {
    val base = file.split("/").toVector.dropRight(1)
    val parts = target.split("/").toVector.foldLeft(base) {
      case (acc, "." | "") => acc
      case (acc, "..")     => acc.dropRight(1)
      case (acc, part)     => acc :+ part
    }
    val bare = parts.mkString("/").stripSuffix(".md")
    if (bare == "index") "/" else "/" + bare.stripSuffix("/index")
  }
}
