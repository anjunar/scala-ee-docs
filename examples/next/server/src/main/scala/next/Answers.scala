package next

import scala.concurrent.{ExecutionContext, Future}

import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.rs.client.{ClientBuilder, WebTarget}
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.ui.html.Html
import com.anjunar.scalaee.ui.rest.PageAnswers
import com.anjunar.scalaee.ui.ssr.UiServer

object Answers:
  private val mapper = JsonMapper.permitAll

  // #answers-client
  /** The client of one page, on the server and in the browser alike. */
  def client(address: String, answers: PageAnswers): WebTarget =
    ClientBuilder.newBuilder.register(JsonMapperFeature(mapper)).register(answers).build().target(address)
  // #answers-client

  def render(document: WebTarget => Html)(using ExecutionContext): Future[String] =
    // #answers-server
    val answers = PageAnswers.recording("http://127.0.0.1:8080")   // where its client calls its own server
    val api     = client("http://127.0.0.1:8080/api", answers)
    UiServer.renderToStringAsync()(document(api)).map(answers.embedIn)
    // #answers-server
