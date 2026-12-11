package com.anjunar.scalaee.docs.content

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

/** A group of pages in the navigation, in reading order. */
final case class DocSection(title: String, paths: Vector[String])

final case class DocLocale(code: String, sections: Vector[DocSection], pages: Vector[DocPage])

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

  def page(path: String, locale: String = DefaultLocale): Option[DocPage] =
    byPath.get(locale).flatMap(_.get(path)).orElse(byPath(DefaultLocale).get(path))

  /** The navigation: a language's own once it lists every page, the English one until then. */
  def sections(locale: String = DefaultLocale): Vector[DocSection] =
    locales.get(locale).filter(_.sections.flatMap(_.paths).toSet == paths.toSet).getOrElse(english).sections

  def sectionOf(path: String, locale: String = DefaultLocale): Option[DocSection] =
    sections(locale).find(_.paths.contains(path))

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
