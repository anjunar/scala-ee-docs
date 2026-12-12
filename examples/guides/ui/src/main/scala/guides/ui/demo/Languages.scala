package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{Property, computed}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{title, title_=}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.i18n.{I18n, I18nConfig, I18nLocale, I18nResolver, I18nRuntime, MessageCatalog, i18n, i18nc}
// #imports

// #catalog
object Messages:
  private val Fr = I18nLocale("fr")

  val catalog: MessageCatalog = MessageCatalog.translations(
    I18nLocale.De -> Seq(
      i18n"Good morning, ${I18n.named("name", "")}" -> "Guten Morgen, {name}",
      i18n"Letters: ${I18n.named("count", 0)}"      -> "{count|# Brief|# Briefe}",
      i18nc"Open" ("a shop")                        -> "Geöffnet",
      i18nc"Open" ("a button")                      -> "Öffnen"
    ),
    Fr -> Seq(
      i18n"Good morning, ${I18n.named("name", "")}" -> "Bonjour, {name}",
      i18n"Letters: ${I18n.named("count", 0)}"      -> "{count|# lettre|# lettres}",
      i18nc"Open" ("a shop")                        -> "Ouvert",
      i18nc"Open" ("a button")                      -> "Ouvrir"
    )
  )

  val config: I18nConfig = I18nConfig(
    I18nResolver(catalog),
    supportedLocales = Seq(I18nLocale.En, I18nLocale.De, Fr),
    defaultLocale = I18nLocale.En
  )
// #catalog

// #languages
final class LanguagesDemo extends ElementComponent:
  val tagName = "div"

  // An application gives its runtime to the root; this example has one of its own to switch.
  private val runtime = I18nRuntime.managed(Messages.config)
  private val letters = Property(1)

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        runtime.supportedLocales.foreach { locale =>
          button(locale.code) { onClick(_ => runtime.setLocale(locale)) }
        }
        button("One more letter") { onClick(_ => letters.modify(_ + 1)) }
      }
      paragraph { text(runtime.text(i18n"Good morning, ${I18n.named("name", "Ada")}")) {} }
      paragraph {
        text(computed(runtime.translate(i18n"Letters: ${I18n.named("count", letters())}"))) {}
      }
      paragraph {
        classes = "demo-result"
        text(runtime.text(i18nc"Open" ("a shop"))) {}
        text(" / ") {}
        text(runtime.text(i18nc"Open" ("a button"))) {}
      }
    }
// #languages

// #usage
final class Inbox(unread: Property[Int]) extends ElementComponent:
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      text(i18n"Inbox") {}                             // a message goes wherever a text goes
      title = i18n"Your letters"                         // attributes take one too
      button(i18nc"Open" ("a button")) {}
      paragraph {
        // a holder of messages
        text(computed(i18n"Letters: ${I18n.named("count", unread())}")) {}
      }
    }
// #usage
