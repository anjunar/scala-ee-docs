package com.example.tasks

import com.anjunar.scalaee.remote.testkit.{RemoteTestKit, TestPage}
import com.anjunar.scalaee.remote.{Remote, RemoteSettings}
import com.anjunar.scalaee.servlet.container.Servlets

import java.nio.file.Files

/** Uses the pages as their user does, without a browser and without a network. */
class TasksSuite extends munit.FunSuite:

  /** A page that has read what it shows. */
  private def shown(page: TestPage): TestPage = { page.await(page.exists("h1")); page }

  private def titles(page: TestPage): Seq[String] = page.all("li").map(_.text)

  /** A server with a database of its own, on which `test` opens windows. */
  private def running(test: (String => TestPage) => Unit): Unit =
    val database = Data.open(Files.createTempDirectory("tasks").resolve("tasks.db"))
    val tasks    = new Tasks(database)
    val info     = Servlets.deployment
    Remote.install(info, RemoteSettings().setAnonymous(true).setSecret("the secret of the tests, and of nobody else").setFormMapper(Deployment.forms))(new Office(_, tasks))
    val site = RemoteTestKit.deploy(info)
    try test(address => shown(site.browser().open(address)))
    finally
      site.stop()
      database.source.close()

  // #test
  test("what one window adds and ticks, the other shows"):
    running { open =>
      val (mine, theirs) = (open("/"), open("/"))
      mine.field("Title").enter("Water the plants")
      mine.button("Add").click()
      assertEquals(titles(mine), Seq("Water the plants"))
      theirs.await(titles(theirs) == Seq("Water the plants"))
      theirs.field("Done").check()
      mine.await(mine.field("Done").isChecked)
    }
  // #test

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
      list.await(list.exists("textarea"))
      val other = open(list.address)
      other.field("Title").enter("Water the garden")
      other.button("Save").click()
      other.await(titles(other) == Seq("Water the garden"))
      list.field("Note").enter("On Sunday")
      list.button("Save").click()
      assert(list.text.contains("Somebody changed this task"), list.text)
    }

  test("what is typed outlives a restart of the server"):
    running { open =>
      val page = open("/")
      page.field("Title").enter("Water the")
      page.resume()
      page.await(page.exists("form"))
      assertEquals(page.field("Title").value, "Water the")
      page.field("Title").enter("Water the plants")
      page.button("Add").click()
      page.link("Water the plants").click()
      page.await(page.exists("textarea"))
      page.field("Note").enter("On Sunday")
      page.resume()
      page.await(page.exists("textarea"))
      assertEquals(page.field("Note").value, "On Sunday")
      page.button("Save").click()
      page.await(page.address == "/")
    }

  test("the table and the page for an address that has none"):
    running { open =>
      val table = open("/table")
      table.await(table.text.contains("Title"))
      assert(open("/elsewhere").text.contains("Page not found"))
    }
