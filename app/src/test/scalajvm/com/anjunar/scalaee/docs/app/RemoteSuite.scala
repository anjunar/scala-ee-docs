package com.anjunar.scalaee.docs.app

import com.anjunar.scalaee.docs.DocsSite
import com.anjunar.scalaee.docs.content.DocsSearchIndex
import com.anjunar.scalaee.docs.ui.{DocComponents, DocsFiles}
import com.anjunar.scalaee.ui.remote.testkit.TestPage
import com.anjunar.scalaee.ui.ssr.UiServer

import java.util.Locale
import java.util.concurrent.Executors
import scala.concurrent.duration.{Duration, DurationInt}
import scala.concurrent.{Await, ExecutionContext, Future}

/** The site on a server of the JVM: every page as a document, by many threads at once, and what a reader does with a page
  * that lives there. The test kit is the browser, without the programs that fill the islands.
  */
class RemoteSuite extends munit.FunSuite {
  override val munitTimeout: Duration = 2.minutes

  private def open(path: String): TestPage = TestPage(RemoteServer.pages, path)

  private def document(path: String): String = {
    val made = UiServer.environment()
    Await.result(UiServer.renderToStringAsync(made)(RemoteServer.document(path))(using made.executionContext), 30.seconds)
  }

  private def isSearching(page: TestPage): Boolean = page.all(".doc-search__panel").nonEmpty

  private def isOpen(page: TestPage): Boolean = page.one(".doc-sidebar").attribute("class").exists(_.contains("is-open"))

  test("many threads render every page at once, and each gets the same") {
    val before = Locale.getDefault
    val pool   = Executors.newFixedThreadPool(16)
    given ExecutionContext = ExecutionContext.fromExecutor(pool)
    try {
      Locale.setDefault(Locale.GERMANY)
      val rounds = Future.sequence((1 to 6).toVector.map { round =>
        Future.sequence(scala.util.Random(round).shuffle(DocsSite.paths()).map(path => Future(path -> document(path)))).map(_.toMap)
      })
      val made = Await.result(rounds, 90.seconds)
      made.head.foreach { (path, html) =>
        assert(html.contains("<h1"), path)
        assert(!html.contains("doc-missing"), path)
        made.tail.foreach(other => assert(other(path) == html, s"$path is not the same each time"))
      }
      // The index of the search is built by whoever asks first.
      val answers = Await.result(Future.sequence((1 to 64).map(_ => Future(DocsSearchIndex.of("en").search("orm transactions").map(_.entry.heading)))), 30.seconds)
      assertEquals(answers.distinct.size, 1)
    } finally {
      Locale.setDefault(before)
      pool.shutdown()
    }
  }

  test("the language of the server's machine changes nothing") {
    val before = Locale.getDefault
    def documents(language: String): Map[String, String] = {
      Locale.setDefault(Locale.forLanguageTag(language))
      DocsSite.paths().map(path => path -> document(path)).toMap
    }
    try {
      val english = documents("en")
      // In Turkish the small letter of I is another one, and Arabic has digits of its own.
      for {
        language     <- Vector("tr", "ar-EG-u-nu-arab")
        (path, html) <- documents(language)
      } assert(html == english(path), s"$path is another one in $language")
      Locale.setDefault(Locale.forLanguageTag("tr"))
      assertEquals(DocsSearchIndex.slug("Inject IDs"), "inject-ids")
    } finally Locale.setDefault(before)
  }

  test("many readers at once each have a page of their own") {
    val pool = Executors.newFixedThreadPool(16)
    given ExecutionContext = ExecutionContext.fromExecutor(pool)
    val words = Vector("orm transactions", "validation", "json views", "websocket", "tables", "cdi producers")
    try {
      val readers = Future.sequence((0 until 60).toVector.map(number => Future {
        val page = open(DocsSite.paths()(number))
        page.one(".doc-search-button").click()
        page.one(".doc-search__input").enter(words(number % words.size))
        page.await(page.all(".doc-search__hit").nonEmpty)
        val to = page.all(".doc-search__hit").head.attribute("href").get
        page.one(".doc-search__input").press("Enter")
        page.await(!isSearching(page))
        assertEquals(page.address, to)
        page.one(".doc-nav__back").click()
        page.close()
        number % words.size -> to
      }))
      val answers = Await.result(readers, 60.seconds)
      assertEquals(answers.distinct.size, words.size) // the same words, the same answer
    } finally pool.shutdown()
  }

  test("a page's address has letters, digits and hyphens only") {
    DocsSite.paths().foreach(path => assert(path.matches("/|(/[a-z0-9-]+)+"), path))
  }

  test("the JAR has every file that the library names") {
    DocsFiles.all.foreach { name =>
      assert(getClass.getResource(s"/${DocsFiles.Directory}/$name") != null, name)
    }
  }

  test("a page loads the programs of the examples it has, and no others") {
    def loads(path: String): Set[String] = {
      val html = document(path)
      DocsFiles.all.filter(name => name.endsWith(".js") && html.contains(s"/assets/$name\"")).toSet
    }
    assertEquals(loads("/start/quickstart"), Set(DocsFiles.Aids))
    assertEquals(loads("/"), Set(DocsFiles.Aids, DocsFiles.Showpieces))
    assertEquals(loads("/guides/ui/forms"), Set(DocsFiles.Aids, DocsFiles.UiExamples))
    assertEquals(loads("/guides/ui/ember/lists"), Set(DocsFiles.Aids, DocsFiles.EmberExamples))
    assert(DocComponents.examples.size > 70)
  }

  test("the search opens, answers, and leads to the answer the keys have chosen") {
    val page   = open("/")
    val button = page.one(".doc-search-button")
    button.click()
    assert(isSearching(page))
    assertEquals(button.attribute("aria-expanded"), Some("true"))
    page.one(".doc-search__input").enter("orm transactions")
    page.await(page.all(".doc-search__hit").size > 2)
    def chosen: Int = page.all(".doc-search__hit").indexWhere(_.attribute("aria-selected").contains("true"))
    val field       = page.one(".doc-search__input")
    assertEquals(chosen, 0)
    field.press("ArrowUp")
    assertEquals(chosen, 0)
    val wanted = page.all(".doc-search__hit").indexWhere(_.attribute("href").contains("/guides/orm#transactions"))
    assert(wanted >= 0)
    (1 to wanted).foreach(_ => field.press("ArrowDown"))
    assertEquals(chosen, wanted)
    field.press("Enter")
    page.await(!isSearching(page))
    assertEquals(page.address, "/guides/orm#transactions")
    assertEquals(page.one("article h1").text, "ORM")
  }

  test("the search closes by a click on an answer, Escape, its button, a click beside it, and the keys that open it") {
    val page   = open("/")
    val button = page.one(".doc-search-button")
    button.click()
    page.one(".doc-search__input").enter("validation")
    page.await(page.all(".doc-search__hit").nonEmpty)
    val first = page.all(".doc-search__hit").head
    val to    = first.attribute("href").get
    first.click()
    page.await(!isSearching(page))
    assertEquals(page.address, to)

    button.click()
    assertEquals(page.all(".doc-search__hit").size, 0) // what was asked before is gone
    page.one(".doc-search__input").enter("xyzzy")
    page.one(".doc-search__input").press("Escape")
    assert(!isSearching(page))
    button.press("Escape") // nothing to close
    button.click()
    page.one(".doc-search__close").click()
    assert(!isSearching(page))
    button.click()
    page.one(".doc-search__scrim").click()
    assert(!isSearching(page))
    // `docs.js` clicks the button for Ctrl+K, whether the dialog is there or not.
    button.click()
    button.click()
    assert(!isSearching(page))
  }

  test("the navigation folds, leads out of a guide without leaving the page, and in again") {
    val page                       = open("/guides/ui/forms")
    def links: Seq[String]         = page.all(".doc-nav__link").flatMap(_.attribute("href"))
    def place(name: String): String = page.one("doc-nav-place").attribute(name).getOrElse("")
    assertEquals(place("at"), "/guides/ui/forms en")
    assert(links.forall(_.startsWith("/guides/ui")))
    val unfolded = links.size
    val group    = page.button("The basics")
    group.click()
    assert(links.size < unfolded)
    assertEquals(group.attribute("aria-expanded"), Some("false"))
    group.click()
    assertEquals(links.size, unfolded)
    page.all(".doc-nav__toggle").headOption.foreach { toggle =>
      val before = toggle.attribute("aria-expanded")
      toggle.click()
      assertNotEquals(toggle.attribute("aria-expanded"), before)
    }
    page.one(".doc-nav__back").click()
    assert(links.contains("/guides/orm"))
    page.one(".doc-nav__back").click()
    assertEquals(place("steps"), "2")
    assert(page.all(".doc-nav__area-title").exists(_.text == "Reference"))
    assertEquals(page.address, "/guides/ui/forms")
    page.one(".doc-nav__link[href=/guides/ui]").click()
    assertEquals(page.address, "/guides/ui")
    assertEquals(page.one(".doc-nav__heading").text, "UI")
    assertEquals(page.all(".doc-nav__link.active").flatMap(_.attribute("href")), Seq("/guides/ui"))
    assertEquals(place("at"), "/guides/ui en")
    // One step out, the page already shown leads in again.
    page.one(".doc-nav__back").click()
    page.one(".doc-nav__link[href=/guides/ui]").click()
    page.await(page.one(".doc-nav__heading").text == "UI")
    page.back()
    assertEquals(page.address, "/guides/ui/forms")
  }

  test("the tabs and the links of a page lead on, and the next page follows") {
    val page = open("/")
    page.all(".doc-tabs__tab").flatMap(_.attribute("href")).foreach { tab =>
      page.one(s".doc-tabs__tab[href=$tab]").click()
      assertEquals(page.address, tab)
      assertEquals(page.all(".doc-tabs__tab.is-current").flatMap(_.attribute("href")), Seq(tab))
    }
    val next = page.one(".doc-pager__link--next").attribute("href").get
    page.one(".doc-pager__link--next").click()
    assertEquals(page.address, next)
  }

  test("the sidebar opens as a drawer and closes again") {
    val page = open("/guides/ui/forms")
    val menu = page.one(".site-menu-toggle")
    def closedBy(what: => Unit): Unit = {
      menu.click()
      assert(isOpen(page))
      assertEquals(page.one(".doc-sidebar__panel > doc-focus").attribute("active"), Some("true"))
      what
      assert(!isOpen(page))
      assertEquals(page.one(".doc-sidebar__panel > doc-focus").attribute("active"), Some("false"))
    }
    closedBy(page.one(".doc-sidebar__close").click())
    closedBy(page.one(".doc-sidebar__scrim").click())
    closedBy(menu.press("Escape"))
    closedBy(page.one(".doc-sidebar__panel > doc-focus").fire("leave")) // the window has become wide
    closedBy(page.one(".doc-nav__link[href=/guides/ui/state]").click())
    assertEquals(page.address, "/guides/ui/state")
  }

  test("the headings of a page unfold, and fold with the one chosen") {
    val page         = open("/guides/orm")
    val title        = page.one(".doc-toc__title")
    def isUnfolded   = page.one(".doc-toc").attribute("class").exists(_.contains("is-unfolded"))
    title.click()
    assert(isUnfolded)
    val link = page.all(".doc-toc__entry a").last
    val fragment = link.attribute("href").get
    link.click()
    assertEquals(page.address, s"/guides/orm$fragment")
    assert(!isUnfolded)
    page.back()
    assertEquals(page.address, "/guides/orm")
  }
}
