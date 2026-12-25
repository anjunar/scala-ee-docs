package com.anjunar.scalaee.docs

import com.anjunar.scalaee.docs.content.{DocNode, DocPage, DocScope, DocsCatalog, DocsSearchIndex, Family, RemoteFacts}
import com.anjunar.scalaee.docs.ui.{DocDocument, DocsPath}

/** The navigation's tree and the search, over the pages as they are and over small ones of their own. */
class NavigationSuite extends munit.FunSuite:

  private def page(source: String, title: String = "Page", path: String = "/page"): DocPage =
    DocPage("en", "page.md", path, title, title, "Summary.", source)

  test("every page has one place in the navigation, and the places are in reading order") {
    val listed = DocsCatalog.sections().flatMap(_.paths)
    assertEquals(listed, listed.distinct)
    assertEquals(listed, DocsCatalog.paths)
    DocsCatalog.paths.foreach(path => assertEquals(DocsCatalog.place(path).flatMap(_.node.path), Some(path)))
  }

  test("the navigation shows a page's guide, else its area, else everything") {
    assertEquals(DocsCatalog.scopeOf("/"), DocScope.Root)
    assertEquals(DocsCatalog.scopeOf("/no/such/page"), DocScope.Root)
    val guides = DocsCatalog.areas().collectFirst { case (area, section) if section.title == "Guides" => area }.get
    assertEquals(DocsCatalog.scopeOf("/guides"), DocScope.Area(guides))
    assertEquals(DocsCatalog.scopeOf("/guides/ui/forms"), DocScope.Book(guides, "/guides/ui"))
    assertEquals(DocsCatalog.scopeOf("/guides/ui"), DocScope.Book(guides, "/guides/ui"))
    assertEquals(DocsCatalog.parentOf(DocScope.Book(guides, "/guides/ui")), Some(DocScope.Area(guides)))
    assertEquals(DocsCatalog.parentOf(DocScope.Area(guides)), Some(DocScope.Root))
    assertEquals(DocsCatalog.parentOf(DocScope.Root), None)
  }

  test("a guide that is all its area has leads straight out to everything") {
    val tutorial = DocsCatalog.scopeOf("/tutorial/model")
    assert(tutorial.isInstanceOf[DocScope.Book], tutorial)
    assertEquals(DocsCatalog.parentOf(tutorial), Some(DocScope.Root))
  }

  test("the way to a page names its guide and its group, and not the group the guide stands in") {
    def way(path: String): Vector[String] = DocsCatalog.place(path).toVector.flatMap(_.way).map(_.label)
    assertEquals(way("/guides/ui/forms"), Vector("UI", "Forms and controls"))
    assertEquals(way("/guides/orm"), Vector("Server and data"))
    assertEquals(way("/start/family"), Vector.empty)
  }

  test("the path is known from the URL before the router is mounted") {
    import com.anjunar.scalaee.ui.router.{Router, RouterConfig}
    given scala.concurrent.ExecutionContext = scala.concurrent.ExecutionContext.global
    def path(url: String, base: String = ""): String =
      val config = RouterConfig(basePath = base)
      DocsPath.of(new Router(DocsSite.routes(), url, config), url, config, "en").get
    assertEquals(path("/en/guides/ui?design=atlas#build"), "/guides/ui")
    assertEquals(path("/en"), "/")
    assertEquals(path("/"), "/")
    assertEquals(path("https://example.org/docs/guides/orm/", "/docs"), "/guides/orm")
    assertEquals(path("/english/page"), "/english/page")
  }

  test("the search's anchors are the page's own, on every page") {
    DocsCatalog.pages().zipWithIndex.foreach { (page, order) =>
      val parts = DocsSearchIndex.entriesOf(page, order).map(entry => (entry.anchor, entry.heading)).drop(1)
      assertEquals(parts, DocDocument.parse(page.source).outline.map(entry => (entry.anchor, entry.title)), page.file)
    }
  }

  test("the home page shows Remote with the code and the numbers of its guide") {
    val guide = DocsCatalog.page("/guides/ui/remote", "en").get.source
    val lines = guide.linesIterator.map(_.trim).toSet
    RemoteFacts.Code.foreach(line => assert(lines(line.trim), line))
    RemoteFacts.Facts.foreach((value, _) => assert(guide.contains(value), value))
  }

  test("every member on the home page's map has its guide") {
    Family.members.foreach(member => assert(DocsCatalog.page(member.guide).isDefined, member.guide))
  }

  test("a part's text is the text shown: no marks, no link targets, no imports, the code as written") {
    val source =
      """The `lead`, with [a link](other.md#x) and **bold**.
        |
        |```scala src=x fold title=Imports
        |import hidden
        |```
        |
        |## First `part`
        |
        || Name | Value |
        ||---|---|
        || `a_b` | one |
        |
        |> [!NOTE]
        |> Mind the gap.
        |
        |[Live example](https://docs.anjunar.com/en/page#first-part "component: ui/counter")
        |
        |## First part
        |
        |```scala
        |# not a heading
        |val x = snake_case
        |```""".stripMargin
    val parts = DocsSearchIndex.entriesOf(page(source), 0)
    assertEquals(parts.map(_.target), Vector("/page", "/page#first-part", "/page#first-part-1"))
    assertEquals(parts.map(_.text), Vector("The lead, with a link and bold.", "Name Value a_b one Mind the gap.", "# not a heading val x = snake_case"))
  }

  test("the search answers with parts that have every word; a title weighs most") {
    val index = new DocsSearchIndex(Vector(
      page("About roots.\n\n## Saving\n\nA save is one statement.", "ORM", "/orm"),
      page("It says save and ORM in its text.", "Other", "/other")
    ))
    assertEquals(index.search("orm").map(_.entry.target), Vector("/orm", "/other"))
    assertEquals(index.search("ORM  save").map(_.entry.target).toSet, Set("/orm#saving", "/other"))
    assertEquals(index.search("  "), Vector.empty)
    assertEquals(index.search("absent"), Vector.empty)
    val excerpt = index.search("statement").head.excerpt
    assertEquals(excerpt.map(_._1).mkString, "A save is one statement.")
    assertEquals(excerpt.filter(_._2).map(_._1), Vector("statement"))
  }

  test("a member's name leads to its guide first") {
    Seq("cdi" -> "/guides/cdi", "orm" -> "/guides/orm", "jax-rs" -> "/guides/jax-rs", "quickstart" -> "/start/quickstart").foreach {
      (query, path) => assertEquals(DocsSearchIndex.of("en").search(query).headOption.map(_.entry.target), Some(path), query)
    }
  }

  test("a group's label has no page, a guide has one and pages below it") {
    val group = DocNode("Group", None, Vector(DocNode("A", Some("/a"))))
    assert(group.isGroup && !group.isBook)
    assert(DocNode("Guide", Some("/g"), Vector(group)).isBook)
    assertEquals(DocNode("Guide", Some("/g"), Vector(group)).paths, Vector("/g", "/a"))
  }
