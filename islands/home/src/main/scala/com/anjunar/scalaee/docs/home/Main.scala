package com.anjunar.scalaee.docs.home

import com.anjunar.scalaee.ui.browser.IslandElement

/** `showpieces.js`: the pieces of the home page in the elements `<doc-showpiece name="module-map" pages="/en">`, where
  * `pages` is what the address of a page has before the page's own path.
  */
object Main {
  def main(args: Array[String]): Unit = IslandElement.define("doc-showpiece") { island =>
    val said  = (attribute: String) => Option(island.element.getAttribute(attribute)).getOrElse("")
    val pages = said("pages")
    val _ = said("name") match {
      case "module-map"          => island.show(new ModuleMap(pages, said("label")))
      case "remote-spotlight"    => island.show(new RemoteSpotlight(pages))
      case "architecture-flow"   => island.show(new ArchitectureFlow(pages))
      case "platform-benchmarks" => island.show(new PlatformBenchmarks)
      case other                 => throw new NoSuchElementException(s"No piece named '$other'.")
    }
  }
}
