package com.anjunar.scalaee.docs.examples.ui

import com.anjunar.scalaee.docs.examples.Stage
import com.anjunar.scalaee.ui.browser.IslandElement
import guides.ui.demo.Demos

/** `examples-ui.js`: the live examples of Scala EE UI in the elements `<doc-example-ui name="ui/counter">`. */
object Main {
  def main(args: Array[String]): Unit =
    IslandElement.define("doc-example-ui")(Stage.fill(_)((name, _) => Demos.all.get(name).map(_())))
}
