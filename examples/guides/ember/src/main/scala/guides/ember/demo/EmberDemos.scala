package guides.ember.demo

import com.anjunar.scalaee.ui.component.AbstractComponent
import ember.editor.toolbar.ToolbarGroup

/** The live examples of the rich-text pages, by the name a page places them with. */
object EmberDemos:
  private def play(source: Source, markdown: String)(tools: Tools => Vector[ToolbarGroup]): AbstractComponent =
    new Playground(Workbench(markdown), source, tools)

  val names: Vector[String] = Vector("overview", "document", "session", "unsaved", "rich-text", "lists", "links",
    "code", "images", "tables", "history", "selection", "clipboard", "mention", "markdown", "json", "html", "input",
    "control", "form-field", "upload").map(name => s"ember/$name")

  /** The example of that name. `assets` is the path the site serves the library's files under. */
  def make(name: String, assets: String): AbstractComponent = name match
    case "ember/overview" => play(Source.Markdown,
      """## Ember
        |
        |One immutable document, edited **here** and written *below*.
        |
        |- typed nodes
        |- one transaction per change
        |
        |```scala
        |val document = session.document
        |```
        |""".stripMargin)(_.all)
    case "ember/document" => play(Source.Tree,
      "## A tree\n\nA paragraph with **one strong** word.\n")(tools => Vector(tools.history, tools.marks, tools.blocks))
    case "ember/rich-text" => play(Source.Markdown,
      "## Rich text\n\nSelect this **important sentence** and change its formatting.\n\n" +
        "A second paragraph can become a heading.\n")(tools => Vector(tools.history, tools.allMarks, tools.blocks))
    case "ember/lists" => play(Source.Markdown,
      "- First task\n- Second task\n  - Nested task\n- Third task\n")(tools => Vector(tools.history, tools.lists))
    case "ember/links" => play(Source.Markdown,
      "A [**strong link**](https://example.com) sits beside ordinary text.\n")(tools =>
      Vector(tools.history, tools.marks, tools.links))
    case "ember/code" => play(Source.Markdown,
      "A listing:\n\n```scala\nval message = \"Hello\"\nprintln(message)\n```\n\nA paragraph after it.\n")(tools =>
      Vector(tools.history, tools.code))
    case "ember/images" => play(Source.Markdown,
      s"A drawing ![Boats in a harbour]($assets/harbour.svg) beside text.\n")(tools => Vector(tools.history, tools.images))
    case "ember/tables" => play(Source.Markdown,
      "| Module | Purpose |\n| --- | --- |\n| Core | Document |\n| UI | View |\n\nA paragraph after the table.\n")(tools =>
      Vector(tools.history, tools.marks, tools.tables))
    case "ember/history" => play(Source.Markdown,
      "Edit this **sentence** and undo your change.\n")(tools => Vector(tools.history, tools.marks, tools.blocks))
    case "ember/mention" =>
      new Playground(Mentions.workbench("Ask [@Ada Lovelace](person:ada) about it.\n"), Source.Json, Mentions.tools)
    case "ember/session"    => new SessionExample
    case "ember/unsaved"    => new UnsavedExample
    case "ember/selection"  => new SelectionExample
    case "ember/clipboard"  => new ClipboardExample
    case "ember/markdown"   => new MarkdownReader
    case "ember/json"       => new JsonReader
    case "ember/html"       => new HtmlReader
    case "ember/input"      => new InputExample
    case "ember/control"    => new ControlExample
    case "ember/form-field" => new FormFieldExample
    case "ember/upload"     => new UploadExample(s"$assets/harbour.svg")
