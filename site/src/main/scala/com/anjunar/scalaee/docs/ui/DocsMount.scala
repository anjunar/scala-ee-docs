package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.ui.component.AbstractComponent
import guides.ember.demo.EmberDemos

/** Where an application shows the documentation, and what it adds to it.
  *
  * @param prefix     the path the pages are mounted under: empty for a site that is the documentation, `/docs` for one
  *                   that has it beside other pages
  * @param components the live components a page may place (a link with the title `component: <name>`), by name; the documentation's own
  *                   (`DocComponents.standard`) unless given
  * @param assets     the path the application serves the library's files under (`scala-ee-docs/` of its JAR): the
  *                   pictures the live examples show
  * @param ownsHead   whether a page writes its title and description into the document's head while it is shown;
  *                   false for an application that describes every page of its own in one place
  */
final case class DocsMount(
    prefix: String = "",
    components: Map[String, DocsMount => AbstractComponent] = DocComponents.standard,
    assets: String = "/assets",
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
}

/** The components a page places by name: a paragraph that is one link with the title `component: <name>`. The live examples are
  * the components of the guides' example builds, so a page shows the code of what runs beside it.
  */
object DocComponents {

  private val ui: Map[String, () => AbstractComponent] = guides.ui.demo.Demos.all

  val standard: Map[String, DocsMount => AbstractComponent] =
    ui.map((name, make) => name -> ((_: DocsMount) => new LiveExample(name, make))) ++
      EmberDemos.names.map(name =>
        name -> ((mount: DocsMount) => new LiveExample(name, () => EmberDemos.make(name, mount.assets)))
      ) +
      ("module-map" -> (mount => new ModuleMap(mount))) +
      ("remote-spotlight" -> (mount => new RemoteSpotlight(mount))) +
      ("home-metrics" -> (mount => new HomeMetrics(mount))) +
      ("architecture-flow" -> (mount => new ArchitectureFlow(mount))) +
      ("platform-benchmarks" -> (_ => new PlatformBenchmarks))
}
