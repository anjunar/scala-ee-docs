package guides.cdi

import scala.annotation.StaticAnnotation
import scala.collection.mutable.ArrayBuffer

// #imports
import com.anjunar.scalaee.annotation.{PostConstruct, PreDestroy, Priority}
import com.anjunar.scalaee.cdi.context.{ApplicationScoped, Dependent, RequestScoped}
import com.anjunar.scalaee.cdi.event.{Event, Observes, Startup}
import com.anjunar.scalaee.cdi.inject.{Disposes, Instance, Named, Produces, Qualifier, Qualifiers, Singleton}
import com.anjunar.scalaee.cdi.interceptor.{AroundInvoke, Interceptor, InterceptorBinding, InvocationContext}
// #imports

// #beans
trait Greeting:
  def text(name: String): String

@ApplicationScoped class FriendlyGreeting extends Greeting:
  def text(name: String): String = s"Hello, $name!"

@Singleton object Settings:
  @Produces @Named("audience") val audience: String = "Scala EE"

@Dependent class Greeter(greeting: Greeting, @Named("audience") audience: String):
  def greet(): String = greeting.text(audience)
// #beans

// #qualifier
@Qualifier final class Formal extends StaticAnnotation

@Formal @ApplicationScoped class FormalGreeting extends Greeting:
  def text(name: String): String = s"Good day, $name."

@Dependent class Reception(@Formal greeting: Greeting):
  def welcome(name: String): String = greeting.text(name)
// #qualifier

// #events
final case class OrderPlaced(id: Long)

@ApplicationScoped class Orders(placed: Event[OrderPlaced]):
  def place(id: Long): Unit = placed.fire(OrderPlaced(id))

@Singleton class Mailer:
  val confirmed = ArrayBuffer.empty[Long]
  def confirm(@Observes event: OrderPlaced): Unit = confirmed += event.id
// #events

// #interceptor
/** The binding: a class or method that carries it is intercepted. */
@InterceptorBinding final class Timed extends StaticAnnotation

@Interceptor @Timed @Priority(Interceptor.Priority.Application)
class TimingInterceptor(log: CallLog):
  @AroundInvoke def around(context: InvocationContext): Any =
    val started = System.nanoTime()
    try context.proceed()
    finally log.record(context.member.map(_.name).getOrElse("?"), System.nanoTime() - started)

@Singleton class CallLog:
  val calls = ArrayBuffer.empty[String]
  def record(member: String, nanos: Long): Unit = calls += member

@Timed @ApplicationScoped class Reports:
  def monthly(): String = "the monthly report"
// #interceptor

// #producer
trait Connection:
  def query(sql: String): Seq[String]
  def close(): Unit

final class FakeConnection(val url: String) extends Connection:
  var open = true
  def query(sql: String): Seq[String] = Seq(s"$url: $sql")
  def close(): Unit                   = open = false

/** One connection per request, closed when the request ends. */
@Singleton class Connections:
  val closed = ArrayBuffer.empty[String]

  @Produces @RequestScoped def connection(): Connection = FakeConnection("db://orders")

  def close(@Disposes connection: Connection): Unit =
    connection.close()
    closed += "closed"
// #producer

// #lifecycle
@ApplicationScoped class Cache:
  // lazy: the class body stays inert, so the scope can proxy the class itself
  private lazy val entries = scala.collection.mutable.Map.empty[String, String]

  @PostConstruct def warmUp(): Unit = entries("greeting") = "Hello"
  @PreDestroy def flush(): Unit     = entries.clear()

  def get(key: String): Option[String] = entries.get(key)
// #lifecycle

// #lookup
@Dependent class Greetings(@Qualifiers.Any all: Instance[Greeting]): // every Greeting, whatever its qualifiers
  def every(name: String): Seq[String] = all.iterator.map(_.text(name)).toSeq.sorted
// #lookup

// #startup
@Singleton class Warmup:
  var started = false
  def onStart(@Observes event: Startup): Unit = started = true
// #startup
