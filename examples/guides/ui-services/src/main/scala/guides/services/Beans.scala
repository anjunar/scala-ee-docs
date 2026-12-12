package guides.services

// #imports
import com.anjunar.scalaee.cdi.context.{ApplicationScoped, RequestScoped}
import com.anjunar.scalaee.cdi.inject.{Produces, Singleton}
import com.anjunar.scalaee.json.mapper.JsonMapper
import com.anjunar.scalaee.property.{ListProperty, ReadOnlyProperty, computed}
import com.anjunar.scalaee.rs.client.{ClientBuilder, DeferredCalls}
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.ui.cdi.inject
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.rest.{RenderRequest, RenderRequestFilter}
// #imports

// #client
@Singleton object Services:
  /** The calls of the contract, for the browser and for a render on the server. */
  @Produces @Singleton def tasks(request: RenderRequest): DeferredCalls[TasksApi] =
    ClientBuilder.newBuilder
      .register(JsonMapperFeature(JsonMapper.permitAll))
      .register(RenderRequestFilter(request))
      .build()
      .target("/api")
      .calls[TasksApi]
// #client

// #beans
/** What one visitor has chosen: one for a page in the browser, one for each render. */
trait Basket:
  def size: ReadOnlyProperty[Int]
  def add(article: String): Unit

@RequestScoped class BasketState extends Basket:
  private val articles            = ListProperty[String]()
  val size: ReadOnlyProperty[Int] = computed(articles().size)
  def add(article: String): Unit  = articles.add(article)

/** Shared by everybody: it reaches the visitor's basket through a proxy. */
@ApplicationScoped class Shop(basket: Basket):
  def buy(article: String): Unit = if article.nonEmpty then basket.add(article)
// #beans

// #injecting
final class BuyButton(article: String) extends ElementComponent:
  val tagName = "span"

  override def compose(): Unit =
    render(this) {
      val shop = inject[Shop]
      button(s"Buy $article") { onClick(_ => shop.buy(article)) }
    }

final class BasketCount extends ElementComponent:
  val tagName = "span"

  override def compose(): Unit =
    render(this) { text(inject[Basket].size.map(n => s"$n in the basket")) {} }
// #injecting
