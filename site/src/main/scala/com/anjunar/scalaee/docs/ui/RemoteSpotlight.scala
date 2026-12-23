package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.forms.CheckboxInput.checkboxInput
import com.anjunar.scalaee.ui.forms.Input.{input, stringValueProperty}
import com.anjunar.scalaee.ui.html.Anchor.{anchor, href, href_=}
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaHidden, ariaHidden_=, ariaLabel, ariaLabelledBy, ariaLabelledBy_=, ariaLabel_=, id, id_=, placeholder, placeholder_=, role, role_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.on
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.statement.foreach
import org.scalajs.dom

/** Scala EE Remote on the home page: two browser windows with the same page, and the server's code below them. Adding or
  * ticking a task shows the way it takes: from the browser to the handler, into the database, and to every open page.
  *
  * This page has no server, so the way is played here, and slowly. The code shown is the example application's
  * (`examples/ui-remote`), line by line as the guide has it, which `NavigationSuite` checks.
  */
final class RemoteSpotlight(mount: DocsMount) extends ElementComponent {
  import RemoteSpotlight.*

  val tagName = "section"

  private var stored  = Vector(Entry(1, "Water the plants", done = false), Entry(2, "Write the offer", done = true))
  private val windows = Vector(new Browser("Ada", "Call the printer", stored), new Browser("Grace", "", stored))
  private val step    = Property(Step.idle)

  // What is still to be shown of the last action, each with the milliseconds before it.
  private var rest  = List.empty[(Double, () => Unit)]
  private var timer = Option.empty[Int]

  override def compose(): Unit = {
    own(Subscription.onClose(timer.foreach(dom.window.clearTimeout)))
    render(this) {
      classes = "doc-spot"
      ariaLabelledBy = "doc-spot-title"
      div {
        classes = "doc-spot__intro"
        paragraph {
          classes = "doc-spot__name"
          span { classes = "doc-spot__badge"; text("New") {} }
          span { text("Scala EE Remote") {} }
          span { classes = "doc-spot__version"; text("preview 0.9") {} }
        }
        heading(2) { id = "doc-spot-title"; classes = "doc-spot__title"; text("Pages that live on the server") {} }
        paragraph {
          classes = "doc-spot__lead"
          text(
            "A page's components, its handlers and its data stay next to the database, and the browser only shows the page. " +
              "One project for the JVM: no Scala.js, no REST interface for its own pages, no JSON."
          ) {}
        }
        div {
          classes = "doc-spot__actions"
          routerLink(mount.href("/guides/ui/remote"), activeClass = "is-within") {
            classes = "doc-spot__action doc-spot__action--first"
            text("Read the guide →") {}
          }
          anchor("scala-ee-remote on GitHub") { classes = "doc-spot__action"; href = "https://github.com/anjunar/scala-ee-remote" }
        }
      }
      div {
        classes = "doc-spot__stage"
        role = "group"
        ariaLabel = "Two browser windows and one server"
        paragraph { classes = "doc-spot__try"; text("Try it: add a task or tick one, and watch the other window.") {} }
        div { classes = "doc-spot__windows"; windows.foreach(window) }
        div {
          classes = "doc-spot__wires"
          ariaHidden = true
          windows.foreach { browser =>
            span {
              classes = "doc-spot__wire"
              classIf("is-sent", step.map(_.from.contains(browser)))
              classIf("is-answered", step.map(_.to.contains(browser)))
            }
          }
        }
        server()
      }
      ul {
        classes = "doc-spot__facts"
        Facts.foreach { (value, label) =>
          li {
            span { classes = "doc-spot__fact"; text(value) {} }
            span { text(label) {} }
          }
        }
      }
      paragraph {
        classes = "doc-spot__note"
        text("Played in this page, and slower than it is. The code is from ") {}
        anchor("the example application") { href = "https://github.com/anjunar/scala-ee-docs/tree/master/examples/ui-remote" }
        text("; the guide says ") {}
        routerLink(mount.href("/guides/ui/remote#settings-and-cost"), activeClass = "is-within") { text("how the numbers were measured") {} }
        text(".") {}
      }
    }
  }

  private def window(browser: Browser)(using AbstractComponent): Unit =
    div {
      classes = "doc-spot__window"
      role = "group"
      ariaLabel = s"${browser.user}'s browser"
      div { classes = "doc-spot__bar"; text(s"${browser.user}'s browser") {} }
      tag("form") {
        classes = "doc-spot__form"
        input(s"${browser.user}-title", standalone = true) {
          ariaLabel = "Title"
          placeholder = "A new task"
          own(stringValueProperty.bindBidirectional(browser.title))
        }
        button("Add") { buttonType("submit") }
        on("submit") { event =>
          event.preventDefault()
          add(browser)
        }
      }
      paragraph { classes = "doc-spot__problem"; role = "alert"; text(browser.problem) {} }
      ul {
        classes = "doc-spot__tasks"
        foreach(browser.rows, _.id) { shown =>
          val row = shown.get // a task keeps its row
          li {
            tag("label") {
              val box = checkboxInput(s"${browser.user}-done", standalone = true) {}
              box.own(box.value.bindBidirectional(row.done))
              span { text(row.title) {} }
              on("change")(_ => tick(browser, row))
            }
          }
        }
      }
    }

  private def server()(using AbstractComponent): Unit =
    div {
      classes = "doc-spot__server"
      div {
        classes = "doc-spot__bar"
        span { text("The server") {} }
        span { classes = "doc-spot__file"; text("TaskList.scala") {} }
      }
      tag("pre") {
        tag("code") {
          classes = "language-scala"
          Code.zipWithIndex.foreach { (line, at) =>
            span {
              classes = "doc-spot__line"
              classIf("is-running", step.map(_.lines.contains(at)))
              CodeBlock.runs(line, "scala").foreach { (kind, value) =>
                if (kind.isEmpty) text(value) {} else span { classes = kind; text(value) {} }
              }
              text("\n") {}
            }
          }
        }
      }
      paragraph { classes = "doc-spot__status"; role = "status"; text(step.map(_.says)) {} }
    }

  // ---- what happens ---------------------------------------------------------------------------------------------

  private def add(browser: Browser): Unit = {
    finish()
    val title = browser.title.get.trim
    browser.problem.set("")
    play(
      0.0   -> (() => step.set(Step(s"${browser.user}'s browser tells the server that the form was sent.", from = Some(browser)))),
      800.0 -> (() => step.set(Step("The server checks the model's constraints.", lines = Checking)))
    )(
      if (title.isEmpty)
        List(
          1000.0 -> { () =>
            browser.problem.set("must not be blank")
            step.set(Step("The page says what is wrong. Nothing was saved.", to = Seq(browser)))
          }
        )
      else
        saved(Adding, "one row") {
          stored = stored :+ Entry(stored.map(_.id).max + 1, title, done = false)
          browser.title.set("")
        }
    )
  }

  private def tick(browser: Browser, row: Row): Unit = {
    val done = row.done.get
    finish()
    row.done.set(done)
    play(0.0 -> (() => step.set(Step(s"${browser.user}'s browser tells the server that a box was ticked.", from = Some(browser)))))(
      saved(Ticking, "one box") {
        stored = stored.map(entry => if (entry.id == row.id) entry.copy(done = done) else entry)
      }
    )
  }

  /** The handler's work, then the pages that hear of it. */
  private def saved(handler: Set[Int], difference: String)(change: => Unit): List[(Double, () => Unit)] = List(
    800.0  -> { () => change; step.set(Step("The handler calls the service, which saves the task.", lines = handler)) },
    1100.0 -> (() => step.set(Step("Every open page hears of the change and reads the tasks again.", lines = Hearing))),
    1100.0 -> { () =>
      windows.foreach(_.show(stored))
      step.set(Step(s"Each browser is told the difference, $difference.", to = windows))
    }
  )

  /** Does at once what is left of an earlier action, so that the next one finds the tasks as they are then. */
  private def finish(): Unit = {
    timer.foreach(dom.window.clearTimeout)
    val left = rest
    rest = Nil
    left.foreach((_, show) => show())
  }

  /** Shows one thing after the other, ending with an idle server. */
  private def play(first: (Double, () => Unit)*)(later: List[(Double, () => Unit)]): Unit = {
    rest = first.toList ++ later :+ (1600.0 -> (() => step.modify(last => Step(last.says))))
    next()
  }

  private def next(): Unit = rest match {
    case (0.0, show) :: later => rest = later; show(); next()
    case (wait, show) :: later =>
      timer = Some(dom.window.setTimeout(() => { rest = later; show(); next() }, wait))
    case Nil => timer = None
  }
}

object RemoteSpotlight {

  /** A task as the server has it, and as a window shows it. */
  private final case class Entry(id: Int, title: String, done: Boolean)
  private final class Row(val id: Int, val title: String, isDone: Boolean) { val done: Property[Boolean] = Property(isDone) }

  private final class Browser(val user: String, typed: String, entries: Seq[Entry]) {
    val title: Property[String]     = Property(typed)
    val problem: Property[String]   = Property("")
    val rows: Property[Vector[Row]] = Property(entries.toVector.map(rowOf))

    def show(entries: Seq[Entry]): Unit = entries.foreach { entry =>
      rows.get.find(_.id == entry.id) match {
        case Some(row) => row.done.set(entry.done)
        case None      => rows.modify(_ :+ rowOf(entry))
      }
    }

    private def rowOf(entry: Entry): Row = new Row(entry.id, entry.title, entry.done)
  }

  /** @param from the window whose message is on its way to the server
    * @param to   the windows the server answers
    */
  private final case class Step(says: String, lines: Set[Int] = Set.empty, from: Option[Browser] = None, to: Seq[Browser] = Nil)

  private object Step { val idle: Step = Step("The server waits for an event.") }

  /** The lines of `examples/ui-remote`, TaskList.scala, as the snippets of `guides/ui/remote.md` have them. */
  private[docs] val Code: Vector[String] = Vector(
    "on(\"submit\", EventRule.prevent) { _ =>",                                                  // 0
    "  if fresh.validate() then",                                                                // 1
    "    Remote.later:",                                                                         // 2
    "      tasks.add(fresh.value.get)",                                                          // 3
    "      fresh.setModel(new Task)",                                                            // 4
    "      fresh.resetInteractionState()",                                                       // 5
    "}",                                                                                         // 6
    "on(\"change\") { _ => Remote.later(tasks.tick(task.get.id.get, done.value.get)) }",         // 7
    "own(tasks.onChange(() => Remote.later(shown.set(tasks.all))(using this)))"                  // 8
  )

  private val Checking = Set(0, 1)
  private val Adding   = Set(2, 3, 4, 5)
  private val Ticking  = Set(7)
  private val Hearing  = Set(8)

  /** From `guides/ui/remote.md`, "What it is for" and "Settings and cost". */
  private[docs] val Facts: Vector[(String, String)] = Vector(
    "33 KB"  -> "is the browser's whole program, ready-made",
    "156 KB" -> "of the server's memory for an open page",
    "0.3 ms" -> "until half of the answers are ready, with 5,000 users at work"
  )
}
