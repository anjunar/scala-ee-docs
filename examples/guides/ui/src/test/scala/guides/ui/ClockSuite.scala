package guides.ui

import com.anjunar.scalaee.ui.browser.testkit.TestRoot
import com.anjunar.scalaee.ui.component.{Runtime, UiEnvironment}
import com.anjunar.scalaee.ui.testkit.ManualDispatcher
import guides.ui.demo.*

import scala.concurrent.Promise
import scala.concurrent.duration.*

/** Time and answers, in the test's hands. */
class ClockSuite extends munit.FunSuite:

  // #clock
  test("the stopwatch counts seconds, and stops with its component"):
    val clock       = new ManualDispatcher                    // the UI thread of this tree: it runs when told to
    val environment = new UiEnvironment(clock, (error, where) => fail(where, error))
    val root        = new TestRoot()
    var log         = Vector.empty[String]
    val stopwatch   = Runtime.mountRoot(new Stopwatch(line => log :+= line), root, environment)

    assert(root.html.contains("Running for 0 s"), root.html)
    clock.advance(3.seconds)
    assert(root.html.contains("Running for 3 s"), root.html)

    Runtime.unmount(stopwatch)
    assertEquals(clock.pending, 0)                            // nothing is left behind
    assertEquals(log, Vector("composed", "disposed"))
  // #clock

  // #answer
  test("an answer arrives when the test lets it"):
    val clock       = new ManualDispatcher
    val environment = new UiEnvironment(clock, (error, where) => fail(where, error))
    val root        = new TestRoot()
    val answer      = Promise[Int]()
    Runtime.mountRoot(new Stock(() => answer.future)(using environment.executionContext), root, environment)

    assert(!root.html.contains("in stock"), root.html)
    answer.success(3)
    clock.runPending()
    assert(root.html.contains("3 in stock"), root.html)
  // #answer
