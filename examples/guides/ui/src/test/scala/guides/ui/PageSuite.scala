package guides.ui

import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.i18n.{I18n, I18nLocale, I18nResolver, I18nRuntime, i18n}
import com.anjunar.scalaee.ui.ssr.UiServer
import guides.ui.demo.*

import scala.concurrent.{ExecutionContext, Future}

/** Whole pages, as the server renders them. */
class PageSuite extends munit.FunSuite:
  private given ExecutionContext = scala.scalajs.concurrent.JSExecutionContext.queue

  override def munitExecutionContext: ExecutionContext = scala.scalajs.concurrent.JSExecutionContext.queue

  // #render
  /** What the server's handler does for an address: the HTML, and the status it belongs to. */
  private def page(url: String): Future[(Int, String)] =
    val document = new ShopDocument(url, Products())
    UiServer
      .renderToStringAsync(UiServer.environment())(document)
      .map(html => (document.status, "<!doctype html>" + html))
  // #render

  // #routes-test
  test("a page below a page"):
    page("/products/42?sort=name").map { (status, html) =>
      assertEquals(status, 200)
      assert(html.contains("<h1>") && html.contains("Kettle"), html)
      assert(html.indexOf("Cup") < html.indexOf("Teapot"), html) // sorted as the query asks
    }

  test("an address without a page"):
    page("/products/teapot").map { (status, html) =>
      assertEquals(status, 404)
      assert(html.contains("/products/teapot does not exist."), html)
    }

  test("a page whose data is missing"):
    page("/products/7").map { (status, html) =>
      assertEquals(status, 500)
      assert(html.contains("Something went wrong"), html)
    }
  // #routes-test

  test("the document's head"):
    page("/").map { (_, html) =>
      assert(html.contains(">The shop</title>"), html)
      assert(html.contains("lang=\"en\""), html)
    }

  test("a fetch is waited for"):
    val stock = new Stock(() => Future(3))
    UiServer.renderToStringAsync()(stock).map(html => assert(html.contains("3 in stock"), html))

  // #i18n-test
  test("a message in three languages"):
    val resolver = I18nResolver(Messages.catalog)
    def letters(count: Int, language: String) =
      resolver.resolve(i18n"Letters: ${I18n.named("count", count)}", I18nLocale(language))
    assertEquals(letters(1, "de"), "1 Brief")
    assertEquals(letters(2, "de"), "2 Briefe")
    assertEquals(letters(0, "fr"), "0 lettre")           // French counts nothing as one
    assertEquals(letters(2, "es"), "Letters: 2")         // no Spanish: the source text
  // #i18n-test

  test("an inbox in German"):
    val runtime = I18nRuntime.managed(Messages.config, I18nLocale.De)
    val html    = UiServer.renderToString(UiServer.environment(runtime))(new Inbox(com.anjunar.scalaee.property.Property(2)))
    assert(html.contains("2 Briefe") && html.contains("Öffnen"), html)
