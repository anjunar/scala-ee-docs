package guides.ember

import com.anjunar.scalaee.ui.component.Runtime
import com.anjunar.scalaee.ui.ssr.{SsrRoot, UiServer}

class EmberSuite extends munit.FunSuite:

  test("a document from commands, as Markdown and HTML"):
    // #formats-use
    val document = Headless.write()
    assertEquals(Headless.markdown(document), "Hello, **Ember**\n")
    assert(Headless.html(document).contains("<strong>Ember</strong>"))
    // #formats-use

  test("the editor in a form"):
    // #form-use
    val article = Article()
    article.body.set("## Notes\n\nFirst *draft*.\n")
    val root = new SsrRoot()                             // rendered as the server renders it
    Runtime.mountRoot(new ArticleForm(article), root, UiServer.environment())
    val html = root.collectHtml()
    assert(html.contains("<textarea") && html.contains("First *draft*."), html) // works without JavaScript too
    // #form-use
