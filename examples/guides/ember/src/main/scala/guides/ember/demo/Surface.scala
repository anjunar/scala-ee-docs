package guides.ember.demo

// #imports
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.browser.{DomNodes, Rendering}
import com.anjunar.scalaee.ui.component.Runtime
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.setAttribute
import com.anjunar.scalaee.ui.html.ClassDsl.{addClass, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import ember.editor.browser.*
import ember.editor.browsersupport.{EditorBindings, HistoryBindings, TableBindings, TableSelectionView}
import ember.editor.clipboard.BrowserClipboardController
import ember.editor.codehighlighting.CodeDecorations
import ember.editor.input.{BusyPolicy, ControllerState, EditorMode, TabPolicy, WriteIntent}
import ember.editor.toolbar.{EditorDialogService, EditorToolbar, ToolbarGroup}
import ember.editor.ui.DocumentView
import org.scalajs.dom
// #imports

// #browser
/** The browser's half of an editor: it reads the selection and the input of a rendered document and
  * writes the selection back. On the server there is none of it.
  */
final class BrowserSide(
    bench: Workbench,
    view: DocumentView,
    element: dom.HTMLElement,
    report: String => Unit
):
  private val session = bench.session

  val selection: SelectionPort = SelectionPort.detached(session, view, element)

  val input: BrowserInputController = BrowserInputController.detached(
    session,
    view,
    selection,
    bindings = EditorBindings.everything,      // what the browser wants done, as commands
    // Tab: to the next cell, in code and lists it indents
    keyboard = TableBindings.tabNavigation ++
      EditorBindings.tabIndentation ++ EditorBindings.everythingKeyboard ++ TableBindings.keyboard,
    tabPolicy = TabPolicy.IndentsUntilEscape,  // Escape, then Tab leaves the editor
    mode = EditorMode.Editable,
    // what the view is compared with after a native change
    semantics = Some(bench.html),
    // a change from outside waits for a running composition
    busyPolicy = BusyPolicy.Defer
  )
  bench.compositions.bind(input)

  private val clipboard = BrowserClipboardController(session, selection, input, bench.clipboard,
    report = _.left.foreach(error => report(error.message)))

  // a composed word is one undo step
  private val grouping  = HistoryBindings.groupCompositions(input, bench.history)
  private var colours   = Option.empty[CodeDecorations]
  private var cells     = Option.empty[TableSelectionView]

  def ready: Boolean = input.mode == EditorMode.Editable && input.state == ControllerState.Ready

  /** After a click on a button: the focus, and the caret where it was in the text. */
  def backToText(): Unit =
    selection.scope.focus()
    selection.write(session.selection, WriteIntent.Explicit)

  /** Called once hydration has claimed the page: before that the text nodes are not this editor's. */
  def attach(): Unit =
    selection.attach()
    input.attach()
    colours = Some(CodeDecorations.attach(session, view))
    cells = Some(TableSelectionView.attach(session, view, selection))

  def dispose(): Unit =
    cells.foreach(_.dispose())
    colours.foreach(_.dispose())
    clipboard.dispose()
    grouping.dispose()
    input.dispose()
    bench.compositions.release()
    selection.dispose()
// #browser

// #surface
/** A document to edit: a toolbar, the place for its questions, and the document's view. */
final class Surface(
    bench: Workbench,
    label: String,
    tools: Tools => Vector[ToolbarGroup],
    report: String => Unit = _ => ()
) extends ElementComponent:
  val tagName = "div"

  private var view: DocumentView        = null
  private var side: Option[BrowserSide] = None

  val readOnly = Property(false)

  def browser: Option[BrowserSide] = side

  override def compose(): Unit =
    addClass("scalajs-ui-editor")  // the look of the controls' editor
    val service = EditorDialogService(
      bench.session, bench.generator, () => side.exists(_.ready), bench.links, bench.media
    )
    own(Subscription.onClose(service.dispose()))
    val back    = () => side.foreach(_.backToText())
    val asking  = AskForm(service, back)
    val offered = Tools(bench, () => side.exists(_.ready), back, asking, service)

    render(this) {
      val bar = div { classes = "scalajs-ui-editor__toolbar" }
      child(asking) {}
      val paper = div { classes = "scalajs-ui-editor__surface" }
      paper.setAttribute("aria-label", label)

      // the same on the server and in the browser
      view = DocumentView.mountChild(bench.session, paper, bench.views)
      if Rendering.isBrowser then
        val element = DomNodes.raw(paper.host).asInstanceOf[dom.HTMLElement]
        side = Some(BrowserSide(bench, view, element, report))

      val toolbar = EditorToolbar(bench.session, side.map(_.selection).orNull, Vector.empty,
        name = "Edit the text", groups = tools(offered))
      Runtime.mount(toolbar, bar)

      side.foreach { browser =>
        own(readOnly.onChange { (_, locked) =>
          browser.input.setMode(if locked then EditorMode.ReadOnly else EditorMode.Editable)
          toolbar.refresh()        // no commit tells it
        })
        Rendering.afterHydration {
          browser.attach()
          toolbar.refresh()
        }
      }
    }

  override protected def onDispose(): Unit =
    side.foreach(_.dispose())
    if view != null then view.dispose()
// #surface
