package next

import scala.concurrent.ExecutionContext

import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.json.mapper.annotation.JsonId
import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.rs.*
import com.anjunar.scalaee.rs.client.{ClientBuilder, DeferredCalls}
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.rs.runtime.RestApplication
// #events-imports
import com.anjunar.scalaee.rs.sse.{EventHub, EventReader, EventStream, SseEvent}
// #events-imports

/** What a listener is told. */
final class Notice:
  @JsonId val id = Property("")
  val text       = Property("")

object Notice:
  def apply(id: String, text: String): Notice =
    val notice = new Notice
    notice.id.set(id)
    notice.text.set(text)
    notice

// #events-contract
@Path("/notices") @Produces("application/json")
trait NoticesApi:
  @GET @Path("/new")
  def added(): EventStream[Notice]
// #events-contract

// #events-server
class NoticesResource extends NoticesApi:
  def added(): EventStream[Notice] = Notices.hub.events

object Notices:
  val hub = new EventHub[Notice]                 // publish from anywhere: every open stream gets it

  def publish(notice: Notice): Unit = hub.publish(notice)
// #events-server

object NoticesClient:
  def api(address: String): DeferredCalls[NoticesApi] =
    ClientBuilder.newBuilder.register(JsonMapperFeature(JsonMapper.permitAll)).build().target(address).calls[NoticesApi]

  def follow(notices: DeferredCalls[NoticesApi], list: ListProperty[String]): AutoCloseable =
    // #events-client
    val open = notices.events(_.added()).foreach(notice => list.add(notice.text.get))
    // #events-client
    open

  def watch(notices: DeferredCalls[NoticesApi], list: ListProperty[String], status: Property[String]): AutoCloseable =
    // #events-reader
    notices.events(_.added()).open(new EventReader[Notice]:
      def onEvent(event: SseEvent[Notice]): Unit    = list.add(event.data.text.get)
      override def onOpen(): Unit                   = status.set("live")         // at first, and after each loss
      override def onLost(cause: Throwable): Unit   = status.set("connecting")   // it comes back by itself
      override def onError(cause: Throwable): Unit  = status.set("refused")      // a 401, a 404: it does not
    )
    // #events-reader
