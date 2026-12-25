package com.anjunar.scalaee.docs.examples.ember

import com.anjunar.scalaee.docs.examples.Stage
import com.anjunar.scalaee.ui.browser.IslandElement
import guides.ember.demo.EmberDemos

/** `examples-ember.js`: the live examples of Ember in the elements `<doc-example-ember name="ember/lists" picture="…">`,
  * where `picture` is the address of `harbour.svg`.
  */
object Main {
  def main(args: Array[String]): Unit =
    IslandElement.define("doc-example-ember")(Stage.fill(_) { (name, said) =>
      Option.when(EmberDemos.names.contains(name))(EmberDemos.make(name, said("picture")))
    })
}
