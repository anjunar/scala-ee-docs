package guides.ember.demo

// #imports
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, ariaPressed, ariaPressed_=, role, role_=, tabIndex, tabIndex_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{addClass, classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import ember.editor.toolbar.ToolbarGroup
// #imports

/** The four forms of one document that the playground shows. */
enum Source(val label: String):
  case Markdown extends Source("Markdown")
  case Json     extends Source("JSON")
  case Html     extends Source("HTML")
  case Tree     extends Source("Tree")

  def of(bench: Workbench): String = this match
    case Markdown => bench.markdown
    case Json     => bench.json
    case Html     => bench.content.replaceAll("<!--ui:[^>]*-->", "") // the runtime's marks of a list's begin and end
    case Tree     => bench.tree

// #playground
/** An editor and below it the document it edits, written anew after every commit. */
final class Playground(
    bench: Workbench,
    first: Source = Source.Markdown,
    tools: Tools => Vector[ToolbarGroup] = _.all
) extends ElementComponent:
  val tagName = "div"

  def this(markdown: String, first: Source, tools: Tools => Vector[ToolbarGroup]) =
    this(Workbench(markdown), first, tools)

  private val shown  = Property(first)
  private val source = Property("")
  private val count  = Property("")
  private val note   = Property("")

  override def compose(): Unit =
    addClass("demo-editor")
    render(this) {
      child(Surface(bench, "Example document", tools, note.set)) {}
      div {
        classes = "demo-editor__tabs"
        for tab <- Source.values do
          button(tab.label) {
            buttonType("button")
            ariaPressed = shown.map(_ == tab)
            classIf("is-active", shown.map(_ == tab))
            onClick(_ => shown.set(tab))
          }
        span { classes = "demo-editor__count"; text(count) {} }
      }
      div {
        classes = "demo-editor__source"
        tabIndex = 0
        ariaLabel = "The document"
        text(source) {}
      }
      div { classes = "demo-error"; role = "status"; text(note) {} }
    }

    def refresh(): Unit =
      source.set(shown.get.of(bench))
      count.set(s"${bench.words} words · ${bench.session.document.size} nodes")

    refresh()
    own(shown.onChange((_, _) => refresh()))
    val commits = bench.session.onCommit { commit =>
      if commit.documentChanged then  // a moved caret changes nothing here
        note.set("")
        refresh()
    }
    own(Subscription.onClose(commits.dispose()))

  override protected def onDispose(): Unit = bench.session.dispose()
// #playground
