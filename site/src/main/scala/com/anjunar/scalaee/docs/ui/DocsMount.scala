package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.content.DocsCatalog
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl.setAttribute
import com.anjunar.scalaee.ui.html.{HeadEntry, Island}
import com.anjunar.scalaee.ui.router.{Router, RouterLinkHandler}

/** Where an application shows the documentation, and what it adds to it.
  *
  * @param prefix     the path the pages are mounted under: empty for a site that is the documentation, `/docs` for one
  *                   that has it beside other pages
  * @param components the live components a page may place (a link with the title `component: <name>`), by name; the documentation's own
  *                   (`DocComponents.standard`) unless given
  * @param file       the address of each of the library's files ([[DocsFiles]]) at this application, by its name
  * @param ownsHead   whether a page writes its title and description into the document's head while it is shown;
  *                   false for an application that describes every page of its own in one place
  */
final case class DocsMount(
    prefix: String = "",
    components: Map[String, DocsMount => AbstractComponent] = DocComponents.standard,
    file: String => String = DocsMount.below("/assets"),
    ownsHead: Boolean = true
) {
  require(prefix.isEmpty || (prefix.startsWith("/") && !prefix.endsWith("/")), s"A prefix is empty or like /docs: $prefix")

  /** The application's path of a page: the page's own below the prefix. */
  def href(path: String): String =
    if (path == "/") { if (prefix.isEmpty) "/" else prefix }
    else prefix + path

  /** The page an application's path shows, if it is below the prefix. */
  def pageOf(appPath: String): Option[String] =
    if (prefix.isEmpty) Some(appPath)
    else if (appPath == prefix) Some("/")
    else if (appPath.startsWith(prefix + "/")) Some(appPath.substring(prefix.length))
    else None

  /** What the address of a page has before the page's own path, as the browser shows it: the router's base and language
    * and the prefix. For links in an island, which knows no router.
    */
  private[ui] def before(using AbstractComponent): String = {
    val page = "/guides"
    val path = href(page)
    RouterLinkHandler.inject
      .map(_.hrefForAppPath(path))
      .orElse(Router.current.map(_.hrefFor(path)))
      .getOrElse(path)
      .stripSuffix(page)
  }
}

object DocsMount {

  /** Files that the application serves under their own names below `path`. */
  def below(path: String): String => String = name => s"$path/$name"
}

/** The components a page places by name: a paragraph that is one link with the title `component: <name>`.
  *
  * What is alive in them is an island, filled by a program of the library's that the page loads (`islands/`): the
  * components of the guides' example builds, so that a page shows the code of what runs beside it, and the pieces of the
  * home page. It runs in a document whose page is not alive, too.
  */
object DocComponents {

  private val Placed = """"component: ((?:ui|ember)/[^"]+)"""".r

  /** The examples that the pages place. */
  val examples: Set[String] = DocsCatalog.pages().flatMap(page => Placed.findAllMatchIn(page.source).map(_.group(1))).toSet

  val standard: Map[String, DocsMount => AbstractComponent] =
    examples.map(name => name -> ((mount: DocsMount) => new LiveExample(name, () => example(name, mount)))).toMap ++
      Seq("module-map", "remote-spotlight", "architecture-flow", "platform-benchmarks")
        .map(name => name -> ((mount: DocsMount) => showpiece(name, mount))) +
      ("home-metrics" -> (mount => new HomeMetrics(mount)))

  private def example(name: String, mount: DocsMount): AbstractComponent =
    if (name.startsWith("ember/"))
      new Filled("doc-example-ember", mount.file(DocsFiles.EmberExamples))({
        setAttribute("name", name)
        setAttribute("picture", mount.file(DocsFiles.Picture))
      })
    else new Filled("doc-example-ui", mount.file(DocsFiles.UiExamples))(setAttribute("name", name))

  private def showpiece(name: String, mount: DocsMount): AbstractComponent =
    new Filled("doc-showpiece", mount.file(DocsFiles.Showpieces))({
      setAttribute("name", name)
      setAttribute("pages", mount.before)
      if (name == "module-map") setAttribute("label", DocsMessages.moduleMap)
    })

  /** An island of the library's, which learns what it needs from its attributes. */
  private final class Filled(tagName: String, program: String)(says: Island ?=> Unit) extends Island(tagName, Seq(HeadEntry.module(program))) {
    override def compose(): Unit = {
      super.compose()
      says(using this)
    }
  }
}
