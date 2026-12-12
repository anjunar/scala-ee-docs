package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{Property, ReadOnlyProperty}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Nav.nav
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.{Route, RouteContext, RouteFailure, Router, RouterConfig}
import com.anjunar.scalaee.ui.router.Router.routerOutlet
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
// #imports

import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.router.RouteMatcher
import com.anjunar.scalaee.ui.statement.when

import scala.concurrent.{ExecutionContext, Future}

final case class Product(id: Int, name: String)

/** Stands for the calls to the server. */
final class Products(using ExecutionContext):
  private val all = Vector(Product(1, "Teapot"), Product(2, "Cup"), Product(42, "Kettle"))

  def list(): Future[Seq[Product]]       = Future.successful(all)
  def find(id: Int): Future[Product] =
    Future(all.find(_.id == id).getOrElse(throw new NoSuchElementException(s"No product $id")))

// #routes
/** The pages of the shop. A route loads what its page shows, and answers the page. */
final class ShopRoutes(products: Products)(using ExecutionContext):

  val routes: Seq[Route] = Seq(
    Route.view("/") { _ =>
      Future.successful(Route.component { heading(1) { text("Welcome") {} } })
    },
    Route.view(
      "/products",
      children = Seq(
        Route.view(":id", constraints = Map("id" -> (_.forall(_.isDigit)))) { context =>
          products.find(context.pathParams("id").toInt).map(new ProductPage(_))
        }
      )
    ) { context =>
      products.list().map(new ProductsPage(_, context.queryParams.get("sort")))
    },
    Route.error("/not-found", status = 404) { context =>
      Future.successful(Route.component {
        heading(1) { text("No such page") {} }
        paragraph { text(s"${context.failure.map(_.state.path).getOrElse("It")} does not exist.") {} }
      })
    },
    Route.error("/failed", status = 500) { _ =>
      Future.successful(Route.component { heading(1) { text("Something went wrong") {} } })
    }
  )
// #routes

// #config
object Shop:
  val config: RouterConfig = RouterConfig(
    basePath = "",                             // "/shop" when the application lives below it
    onFailure = {                                        // which error page answers for what
      case _: RouteFailure.NotMatched => Some("/not-found")
      case _: RouteFailure.LoadFailed => Some("/failed")
    },
    renderErrorsOnServer = true          // the server answers the error page with its status
  )
// #config

// #pages
final class ProductsPage(products: Seq[Product], sort: Option[String]) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      heading(1) { text("Products") {} }
      val shown = if sort.contains("name") then products.sortBy(_.name) else products
      nav {
        shown.foreach { product =>
          routerLink(s"/products/${product.id}") { text(product.name) {} }
        }
      }
      routerOutlet()                                   // where the child route's page stands
    }

final class ProductPage(product: Product) extends ElementComponent:
  val tagName = "article"

  override def compose(): Unit =
    render(this) { heading(2) { text(product.name) {} } }
// #pages

// #shell
/** The frame around the pages. */
final class ShopShell(url: String, products: Products)(using ExecutionContext) extends ElementComponent:
  val tagName = "div"

  private val router = new Router(ShopRoutes(products).routes, url, Shop.config)

  /** For the server's answer. */
  def status: Int = router.responseStatus.get

  override def compose(): Unit =
    Router.provide(router)(using this)                   // links and outlets below find it
    render(this) {
      classIf("is-loading", router.loading)
      nav {
        routerLink("/", activeClass = "here") { text("Home") {} }
        routerLink("/products", activeClass = "here") { text("Products") {} }
      }
      child(router) {}                                   // the page of the current address
    }
// #shell

// #finder
final class RouteFinder extends ElementComponent:
  val tagName = "div"

  private given ExecutionContext = ExecutionContext.global

  private val paths  = Seq("/", "/products", "/products/42", "/products/teapot", "/about")
  private val path   = Property(paths.head)
  private val routes = ShopRoutes(Products()).routes
  // the chain of routes, the outermost first
  private val found  = path.map(RouteMatcher.resolve(routes, _))

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        paths.foreach(p => button(p) { onClick(_ => path.set(p)) })
      }
      paragraph {
        classes = "demo-result"
        text(found.map { chain =>
          if chain.isEmpty then "no route: the error page answers with 404"
          else chain.map(m => s"${m.route.path} ${m.params.mkString(", ")}").mkString("  then  ")
        }) {}
      }
    }
// #finder
