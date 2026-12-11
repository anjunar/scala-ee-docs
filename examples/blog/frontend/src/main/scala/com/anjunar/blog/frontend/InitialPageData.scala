package com.anjunar.blog.frontend

import com.anjunar.scalaee.json.js.JsJson
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.reflection.TypeToken
import scala.concurrent.{ExecutionContext, Future}
import scala.scalajs.js
import scala.scalajs.js.URIUtils.{decodeURIComponent, encodeURIComponent}
import scala.util.{Failure, Success}

/** The public answer of a page's first render (the original's initial state). On the server it records what the page's
  * one public call answered; in the browser it answers that call once from the record, so that hydration sees what the
  * server rendered. A later navigation asks the server again.
  */
final class InitialPageData private (
    url: String,
    recording: Boolean,
    private var replaying: Boolean,
    private var pending: Option[PageSnapshot]
):
  val encoded: Property[String] = Property(InitialPageData.encode(PageSnapshot(url = url)))

  // #get
  /** `call`'s answer, named `request`: recorded on the server, replayed once in the browser. */
  def get[T](request: String)(call: => Future[T])(using token: TypeToken[T], ec: ExecutionContext): Future[T] =
    require(InitialPageData.publicRequest(request), "Only public post answers belong in the initial state")
    if replaying then
      val saved = pending.filter(_.request == request)
        .getOrElse(throw new IllegalStateException("The initial answer does not match the route"))
      pending = None
      if saved.status == 200 then
        Future.successful(BlogJsonClient.mapper.read[T](JsJson.fromJs(js.JSON.parse(saved.body))))
      else Future.failed(new HttpFailure(saved.status))
    else
      val answer = call
      if recording then
        answer.onComplete {
          case Success(value) =>
            val body = js.JSON.stringify(JsJson.toJs(BlogJsonClient.mapper.write(value)))
            encoded.set(InitialPageData.encode(PageSnapshot(url = url, request = request, status = 200, body = body)))
          case Failure(error) =>
            // A failure is replayed too: the browser's first render shows the same error page.
            encoded.set(InitialPageData.encode(PageSnapshot(url = url, request = request, status = HttpFailure.status(error))))
        }
      answer
  // #get

  /** The initial answer is not a cache for later navigation. */
  def finish(): Unit =
    replaying = false
    pending = None

object InitialPageData:
  private val MaxEncodedLength = 8 * 1024 * 1024

  def live(): InitialPageData                = new InitialPageData("", false, false, None)
  def capture(url: String): InitialPageData = new InitialPageData(url, true, false, None)

  def replay(encoded: String, url: String): InitialPageData =
    require(encoded != null && encoded.length <= MaxEncodedLength, "Invalid initial state size")
    val saved = BlogJsonClient.mapper.read[PageSnapshot](JsJson.fromJs(js.JSON.parse(decodeURIComponent(encoded))))
    require(saved.format == 1 && saved.url == url, "The initial state belongs to another page")
    val hasAnswer = saved.request.nonEmpty
    require(
      if hasAnswer then publicRequest(saved.request) && saved.status >= 100 && saved.status <= 599
      else saved.status == 0 && saved.body.isEmpty,
      "Invalid initial answer"
    )
    new InitialPageData(url, false, true, Option.when(hasAnswer)(saved))

  /** The two public answers a page renders from: a list, or one post, by slug. */
  private[frontend] def publicRequest(request: String): Boolean =
    request != null && request.matches("(list|post) .*")

  private[frontend] def encode(snapshot: PageSnapshot): String =
    encodeURIComponent(js.JSON.stringify(JsJson.toJs(BlogJsonClient.mapper.write(snapshot))))
