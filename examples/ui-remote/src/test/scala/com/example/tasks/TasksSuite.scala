package com.example.tasks

import com.anjunar.scalaee.ui.remote.EncryptedStates
import com.anjunar.scalaee.ui.remote.testkit.TestPage

import java.nio.file.Files

/** Uses the pages as their user does, without a browser and without a server. */
class TasksSuite extends munit.FunSuite:

  /** A page that has read what it shows. */
  private def shown(page: TestPage): TestPage = { page.await(page.all("h1").nonEmpty); page }

  private def titles(page: TestPage): Seq[String] = page.all("li").map(_.text)

  /** The pages over a database of their own, on which `test` opens windows. */
  private def running(test: (String => TestPage) => Unit): Unit =
    val directory = Files.createTempDirectory("tasks")
    val database  = Data.open(directory.resolve("tasks.db"))
    val ui        = OpenPages.of(new Tasks(database), EncryptedStates.in(directory.resolve("remote.key")))
    try test(address => shown(TestPage(ui, address)))
    finally
      ui.close()
      database.source.close()

  // #test
  test("what one window adds and ticks, the other shows"):
    running { open =>
      val (mine, theirs) = (open("/"), open("/"))
      mine.field("Title").enter("Water the plants")
      mine.button("Add").click()
      mine.await(titles(mine) == Seq("Water the plants"))
      theirs.await(titles(theirs) == Seq("Water the plants"))
      theirs.field("Done").click()
      mine.await(mine.field("Done").isChecked)
    }
  // #test

  test("the chart follows what another window adds and ticks"):
    running { open =>
      val (list, chart) = (open("/"), open("/progress"))
      def bars          = chart.all(".ui-chart-slot").map(slot => slot.attribute("aria-label").getOrElse(""))
      assertEquals(bars, Seq("To do: Tasks 0", "Done: Tasks 0"))
      list.field("Title").enter("Water the plants")
      list.button("Add").click()
      chart.await(bars == Seq("To do: Tasks 1", "Done: Tasks 0"))
      list.field("Done").click()
      chart.await(bars == Seq("To do: Tasks 0", "Done: Tasks 1"))
    }

  test("a task without a title is not added"):
    running { open =>
      val page = open("/")
      page.button("Add").click()
      assertEquals(titles(page), Nil)
      assert(page.one(".problem").text.nonEmpty)
    }

  test("the second who saves a task is told that it has changed"):
    running { open =>
      val list = open("/")
      list.field("Title").enter("Water the plants")
      list.button("Add").click()
      list.link("Water the plants").click()
      list.await(list.all("textarea").nonEmpty)
      val other = open(list.address)
      other.field("Title").enter("Water the garden")
      other.button("Save").click()
      other.await(titles(other) == Seq("Water the garden"))
      list.field("Note").enter("On Sunday")
      list.button("Save").click()
      list.await(list.text.contains("Somebody changed this task"))
    }

  test("what is typed outlives a restart of the server"):
    running { open =>
      val page = open("/")
      page.field("Title").enter("Water the")
      page.remake()
      page.await(page.all("form").nonEmpty)
      assertEquals(page.field("Title").value, "Water the")
      page.field("Title").enter("Water the plants")
      page.button("Add").click()
      page.link("Water the plants").click()
      page.await(page.all("textarea").nonEmpty)
      page.field("Note").enter("On Sunday")
      page.remake()
      page.await(page.all("textarea").nonEmpty)
      assertEquals(page.field("Note").value, "On Sunday")
      page.button("Save").click()
      page.await(page.address == "/")
    }

  test("a page that nobody uses is parked, and comes back with what was typed"):
    running { open =>
      val page = open("/")
      page.field("Title").enter("Water the")
      assert(page.leaveAlone())
      page.wake()
      page.await(page.all("form").nonEmpty)
      assertEquals(page.field("Title").value, "Water the")
    }

  test("the table and the page for an address that has none"):
    running { open =>
      val table = open("/table")
      table.await(table.text.contains("Title"))
      assert(open("/elsewhere").text.contains("Page not found"))
    }
