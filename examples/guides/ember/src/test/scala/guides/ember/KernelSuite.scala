package guides.ember

// #imports
import ember.editor.core.*
import ember.editor.history.HistoryCommands
import ember.editor.list.{ListCommands, ListKind}
import ember.editor.richtext.*
import guides.ember.demo.*
// #imports

class KernelSuite extends munit.FunSuite:

  private val schema = ExtensionResolver.resolve(Vector(RichText(NodeIdGenerator.sequential()))).fold(errors => fail(errors.toString), _.schema)

  private def textOf(document: Document): String =
    document.inDocumentOrder.collect { case node: TextNode => node.text }.mkString

  test("a document from its nodes") {
    // #build
    val text      = TextNode(NodeId("t"), "Hello", MarkSet.of(StandardMarks.Strong))
    // children are named by their ids
    val paragraph = ParagraphNode(NodeId("p"), Vector(text.id))
    val root      = RootNode(NodeId("root"), Vector(paragraph.id))

    val document = Document.build(schema, root.id, Vector(root, paragraph, text)).toOption.get
    assertEquals(document.childrenOf(root.id), Vector(paragraph.id))
    assertEquals(document.parentOf(text.id), Some(paragraph.id))
    assertEquals(document.inDocumentOrder.map(_.id.value).toList, List("root", "p", "t"))
    // #build

    // #violation
    val ghost    = ParagraphNode(NodeId("p"), Vector(NodeId("ghost")))
    val problems = Document.build(schema, root.id, Vector(root, ghost)).swap.toOption.get
    assertEquals(problems.map(_.getClass.getSimpleName), Vector("MissingChild"))
    assertEquals(problems.head.path.render, "<root>#p.children[0]")
    // #violation

    // #operations
    val exclaim = Operation.SpliceText(text.id, start = 5, deleteCount = 0, inserted = "!")
    val result  = document.applyOperation(exclaim).toOption.get
    assertEquals(textOf(result.document), "Hello!")
    assertEquals(textOf(document), "Hello")                    // the first one is as it was
    assertEquals(result.changes.changedNodes, Set(text.id))

    val end = result.mapping.map(Point.textAfter(text.id, 5))  // where is this place now?
    assertEquals(end, MappedPoint.Preserved(Point.textAfter(text.id, 6)))
    // #operations

    // #atomic
    val refused = document.applyAll(Seq(
      Operation.SpliceText(text.id, 0, 5, "Bye"),
      Operation.Remove(NodeId("ghost"))  // there is no such node
    ))
    assert(refused.isLeft)               // and no document with half of it
    // #atomic
  }

  test("a session and its commits") {
    // #update
    val bench   = Workbench("Hello\n")
    val session = bench.session
    val text    = session.document.inDocumentOrder.collectFirst { case node: TextNode => node.id }.get

    val commit = session.update { tx =>
      tx.spliceText(text, 5, 0, ", Ember")
      tx.select(RangeSelection.caret(Point.textAfter(text, 12)))
    }.toOption.get  // one commit for both
    assertEquals(bench.markdown, "Hello, Ember\n")
    assert(commit.documentChanged && commit.selectionChanged)
    // #update

    // #revisions
    val before = session.state
    session.update(_.select(RangeSelection.caret(Point.textAfter(text, 0))))
    assertEquals(session.state.revision.value, before.revision.value + 1)
    assertEquals(session.state.documentRevision, before.documentRevision)  // nothing to save
    // #revisions

    // #latched
    val failed = session.update { tx =>
      tx.spliceText(text, 0, 5, "Bye")
      tx.remove(NodeId("ghost"))      // fails: so does the whole transaction
      tx.spliceText(text, 0, 0, "?")  // not looked at any more
    }
    assertEquals(failed.left.map(_.getClass.getSimpleName), Left("OperationFailed"))
    assertEquals(bench.markdown, "Hello, Ember\n")
    // #latched

    // #dispatch
    val strong = session.update { tx =>
      // in a transaction with other things
      tx.dispatch(RichText.ToggleMark, StandardMarks.Strong)
      tx.dispatch(RichText.InsertText, "So: ")
    }
    assert(strong.isRight)
    val quoted = session.dispatch(RichText.Quote)  // or in one of its own
    assert(quoted.exists(_.wasHandled))
    assertEquals(bench.markdown, "> **So:&#32;**Hello, Ember\n")
    // #dispatch
  }

  test("listeners") {
    // #listen
    val bench  = Workbench("Hello\n")
    var titles = Vector.empty[String]
    val listening = bench.session.onCommit { commit =>
      if commit.documentChanged then
        titles :+= commit.meta.label.getOrElse(commit.meta.origin.toString)
    }
    bench.session.dispatch(RichText.InsertText, "Oh. ")
    bench.session.update(TransactionMeta.labelled("signature")) { tx =>
      tx.dispatch(RichText.InsertText, "P.")
    }
    assertEquals(titles, Vector("User", "signature"))
    listening.dispose()  // and it hears no more
    // #listen
  }

  test("a listener that changes something") {
    // #enqueue
    val bench    = Workbench("Hello\n")
    var answered = false
    bench.session.onCommit { _ =>
      if !answered then
        answered = true
        val now = bench.session.update(_ => ())  // a commit is being published
        assertEquals(now, Left(UpdateError.NestedUpdate))
        // this runs after it
        bench.session.enqueueUpdate(_.dispatch(RichText.InsertText, " World"))
    }
    bench.caretAfter("Hello")
    assertEquals(bench.markdown, "Hello World\n")
    // #enqueue
  }

  test("a place that is remembered") {
    // #bookmark
    val bench   = Workbench("Image here: .\n")
    val session = bench.session
    val text    = session.document.inDocumentOrder.collectFirst { case node: TextNode => node.id }.get
    val place   = Bookmark(Point.textAfter(text, 12), session.state.revision)

    bench.select("Image here")  // meanwhile the user goes on writing
    session.dispatch(RichText.InsertText, "A picture")

    val now = session.mappingSince(place.revision).flatMap(place.resolve)
    assertEquals(now, Right(Point.textAfter(text, 11)))
    // #bookmark
  }

  test("extensions are checked before anything runs") {
    // #resolve-errors
    val generator = NodeIdGenerator.sequential()
    val twice     = ExtensionResolver.resolve(Vector(RichText(generator), RichText(generator)))
    assertEquals(twice.left.map(_.map(_.getClass.getSimpleName)), Left(Vector("DuplicateExtension")))

    object Needy extends Extension:
      val id                 = ExtensionId("guides.needy")
      override def dependsOn = Vector(ExtensionId("guides.word-limit"))
    val missing = ExtensionResolver.resolve(Vector(RichText(generator), Needy))
    assertEquals(missing.left.map(_.head.getClass.getSimpleName), Left("MissingDependency"))
    // #resolve-errors
  }

  test("a rule, a transform and a field") {
    // #extending
    val ours  = Vector(WordLimit(5), Dashes, EditCounter)
    val bench = Workbench("One two three\n", feature = Feature(extensions = ours))
    bench.caretAfter("three")

    bench.session.dispatch(RichText.InsertText, " -- four")  // the dash counts as a word here
    assertEquals(bench.markdown, "One two three – four\n")

    val over = bench.session.dispatch(RichText.InsertText, " five")
    assert(over.left.exists(_.message.contains("6 words, and 5 are allowed.")))
    assertEquals(bench.markdown, "One two three – four\n")
    assertEquals(bench.session.state.fields(Edits), 1)
    // #extending
  }

  test("a handler of one's own for a command") {
    // #register
    val bench  = Workbench("- one\n- two\n")
    val toggle = ListCommands.ToggleList
    val locked = bench.session.register(toggle, CommandPriority.High) { (scope, kind) =>
      if kind == ListKind.Ordered then CommandResult.Handled  // taken, and nothing done
      else CommandResult.Pass                                 // the list's own handler is next
    }
    bench.caretAfter("one")
    bench.session.dispatch(toggle, ListKind.Ordered)
    assertEquals(bench.markdown, "- one\n- two\n")
    locked.dispose()
    // #register
  }

  test("undo and redo") {
    // #history
    val bench = Workbench("Edit this **sentence**.\n")
    bench.select("this")
    bench.session.dispatch(RichText.InsertText, "that")
    assert(bench.history.canUndo)

    val before = bench.session.state.documentRevision
    bench.session.dispatch(HistoryCommands.Undo)
    assertEquals(bench.markdown, "Edit this **sentence**.\n")
    // an earlier text, a new revision
    assert(bench.session.state.documentRevision.value > before.value)
    assert(bench.session.selection.exists { case range: RangeSelection => !range.isCollapsed })

    assertEquals(bench.history.redo(), Right(true))
    assertEquals(bench.markdown, "Edit that **sentence**.\n")
    assertEquals(bench.history.redo(), Right(false))                       // nothing left
    // #history
  }

  test("what one step of undo is") {
    // #groups
    val bench = Workbench("Start\n")
    bench.caretAfter("Start")
    for letter <- " here" do bench.session.dispatch(RichText.InsertText, letter.toString)
    assertEquals(bench.history.state.undo.size, 1)  // typed in one go: one step

    bench.history.beginGroup(Some("signature"))
    bench.session.dispatch(RichText.InsertParagraph)
    bench.session.dispatch(RichText.InsertText, "Ada")
    bench.session.dispatch(RichText.Quote)
    bench.history.endGroup()
    assertEquals(bench.history.state.undo.size, 2)  // three changes, one step
    bench.history.undo()
    assertEquals(bench.markdown, "Start here\n")
    // #groups

    // #policy
    // cannot be undone
    val quiet = TransactionMeta(history = Some(HistoryPolicy.Ignore))
    bench.session.dispatch(quiet)(RichText.InsertText, "!")
    assertEquals(bench.history.state.undo.size, 1)

    bench.reset()  // an import: Origin.Import
    assert(!bench.history.canUndo)
    // #policy
  }
