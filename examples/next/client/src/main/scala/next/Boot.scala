package next

import scala.concurrent.{ExecutionContext, Future}

import com.anjunar.scalaee.rs.client.WebTarget
import com.anjunar.scalaee.ui.browser.UiBrowser
import com.anjunar.scalaee.ui.html.Html
import com.anjunar.scalaee.ui.rest.PageAnswers
import org.scalajs.dom

/** The browser's half of the page that `Answers` renders on the server. */
object Boot:
  def boot(client: (String, PageAnswers) => WebTarget, document: WebTarget => Html)(using ExecutionContext): Unit =
    // #answers-browser
    val answers = PageAnswers.inPage()                             // what the server's calls were answered
    val api     = client("/api", answers)
    UiBrowser
      .boot(dom.document)(document(api))(Future(dom.window.location.reload()))
      .onComplete(_ => answers.finish())                           // from here on every call goes out
    // #answers-browser
