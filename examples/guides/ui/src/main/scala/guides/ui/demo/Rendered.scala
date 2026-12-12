package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.AttributeDsl.{lang, lang_=}
import com.anjunar.scalaee.ui.html.Body.body
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.{DocumentHead, ElementComponent, HeadEntry, Html}
import com.anjunar.scalaee.ui.html.Head.head
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import org.scalajs.dom
// #imports

import com.anjunar.scalaee.ui.html.FetchComponent.fetch

import scala.concurrent.{ExecutionContext, Future}
import scala.scalajs.js

// #window-size
final class WindowSize extends ElementComponent:
  val tagName = "p"

  // What the server renders, and what the browser must render first as well.
  private val size = Property("The server does not know how large your window is.")

  override def compose(): Unit =
    render(this) {
      classes = "demo-result"
      text(size) {}
      Rendering.afterHydration {                       // once the server's nodes are claimed
        if Rendering.isBrowser then follow()
      }
    }

  private def follow(): Unit =
    def measure(): Unit =
      size.set(s"${dom.window.innerWidth.toInt} × ${dom.window.innerHeight.toInt} pixels")
    val listener: js.Function1[dom.Event, Unit] = _ => measure()
    dom.window.addEventListener("resize", listener)
    own(Subscription.onClose(dom.window.removeEventListener("resize", listener)))
    measure()
// #window-size

// #document
/** The whole page, `<html>` included: the server renders it, the browser hydrates it. */
final class ShopDocument(url: String, products: Products)(using ExecutionContext) extends Html:
  private val headEntries = new DocumentHead
  private val shell       = new ShopShell(url, products)

  def status: Int = shell.status

  override def compose(): Unit =
    DocumentHead.provide(headEntries)(using this)
    headEntries.bind(                         // the defaults; a page below may override them
      HeadEntry.charset(),
      HeadEntry.meta("viewport", "width=device-width, initial-scale=1"),
      HeadEntry.title("The shop"),
      HeadEntry.link("stylesheet", "/main.css"),
      HeadEntry.script("boot", "/main.js", "type" -> "module")
    )(using this)
    render(this) {
      lang = "en"
      head {}                                            // the entries are written here
      body { child(shell) {} }
    }
// #document

// #page-head
final class TitledProduct(product: Product) extends ElementComponent:
  val tagName = "article"

  override def compose(): Unit =
    DocumentHead.current(using this).foreach { head =>   // for as long as this page is shown
      head.bind(
        HeadEntry.title(s"${product.name} · The shop"),
        HeadEntry.meta("description", s"Everything about the ${product.name}.")
      )(using this)
    }
    render(this) { heading(1) { text(product.name) {} } }
// #page-head

// #fetch
final class Stock(load: () => Future[Int])(using ExecutionContext) extends ElementComponent:
  val tagName = "p"

  override def compose(): Unit =
    render(this) {
      fetch(load) { count =>
        text(s"$count in stock") {}
      } { _ =>
        text("The stock is not known.") {}
      }
    }
// #fetch
