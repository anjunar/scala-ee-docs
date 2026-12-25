package com.anjunar.scalaee.docs.ui

/** The library's files for the browser: resources of its JAR below `scala-ee-docs/`, which the application serves and
  * whose addresses `DocsMount.file` says. The styles are the application's to link; a page loads the programs it needs by
  * itself.
  */
object DocsFiles {

  /** Where the files are in the JAR. */
  val Directory = "scala-ee-docs"

  /** The styles of everything the library shows. The controls in the live examples have those of the application. */
  val Styles = "docs.css"

  /** What every page needs of the browser: a small program. */
  val Aids = "docs.js"

  /** The live examples of Scala EE UI, those of Ember with its editor, and the pieces of the home page. */
  val UiExamples    = "examples-ui.js"
  val EmberExamples = "examples-ember.js"
  val Showpieces    = "showpieces.js"

  /** The picture in Ember's examples. */
  val Picture = "harbour.svg"

  /** Every file, by its name. */
  val all: Vector[String] = Vector(Styles, Aids, UiExamples, EmberExamples, Showpieces, Picture)
}
