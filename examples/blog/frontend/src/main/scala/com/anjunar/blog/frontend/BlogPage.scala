package com.anjunar.blog.frontend

import org.scalajs.dom
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.html.AttributeDsl.*
import com.anjunar.scalaee.ui.html.ClassDsl.classes
import com.anjunar.scalaee.ui.dsl.DslLayer.{child, render}
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.i18n.{I18nLocale, I18nRuntime, i18n}
import com.anjunar.scalaee.ui.html.Anchor.{anchor, href}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType, disabled, disabled_=}
import com.anjunar.scalaee.ui.statement.when
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.Footer.footer
import com.anjunar.scalaee.ui.html.Header.header
import com.anjunar.scalaee.ui.html.Main.main
import com.anjunar.scalaee.ui.html.Nav.nav
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.Router
import com.anjunar.scalaee.ui.router.RouterLink.routerLink
import com.anjunar.scalaee.ui.viewport.Viewport.viewport

import scala.concurrent.ExecutionContext
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.property.{Subscription, computed}

final class BlogPage(
  api: BlogApi,
  initial: InitialPageData,
  actions: BlogActions,
  requestUrl: Option[String] = None,
  publicOrigin: String = ""
)(using ExecutionContext)
    extends ElementComponent {
  val tagName = "div"
  private val pages = new BlogRoutes(api, initial, actions)
  private val languageNavigation = new LanguageNavigation()
  private var router: Router = null

  def responseStatus: Int = if (router == null) 503 else router.responseStatus.get

  override def compose(): Unit = {
    import com.anjunar.scalaee.ui.html.AttributeDsl.{setAttribute as attr}
    PageHead.provide(if (Rendering.isBrowser(using this)) PageHead.browserOrigin else publicOrigin)(using this)
    val initialUrl = requestUrl.orElse(Rendering.browserUrl(using this)).getOrElse("/")
    // The runtime is the tree's, made for the URL's language by the boot (Main.i18nFor); the router switches it.
    val translations = I18nRuntime.require(using this)
    LanguageNavigation.provide(languageNavigation)(using this)
    if (Rendering.isBrowser(using this)) {
      val stopListening = AccountLink.listen()
      own(Subscription.onClose { stopListening() })
      // The static document root is outside this component's DSL tree.
      own(translations.locale.observe(locale =>
        dom.document.documentElement.asInstanceOf[dom.HTMLElement].lang = locale.code
      ))
    }
    router = new Router(pages.routes, initialUrl, BlogRoutes.config)
    Router.provide(router)(using this)

    def changeLanguage(next: I18nLocale): Unit =
      if (!languageNavigation.blocked.get && translations.locale.get != next) {
        val state = router.state.get
        // Account links may already have removed their secret fragment from the browser URL.
        val suffix = if (Rendering.isBrowser(using this)) dom.window.location.search + dom.window.location.hash
        else state.search + state.hash
        router.navigate(router.localizedPath(state.path, next) + suffix)
      }

    render(this) {
      classes = "blog"
      anchor() {
        classes = "skip-link"
        href = "#main-content"
        text(i18n"Skip to content") {}
      }
      header {
        classes = "site-header"
        routerLink("/") { link ?=>
          classes = "brand"
          link.own(translations.locale.observe(locale => href = router.localizedPath("/", locale)))
          text("Anjunar") {}
          span { classes = "brand-note"; text(i18n"Journal") {} }
        }
        div {
          classes = "site-navigation"
          nav {
            ariaLabel = i18n"Main navigation"
            routerLink("/") { link ?=>
              link.own(translations.locale.observe(locale => href = router.localizedPath("/", locale)))
              text(i18n"Latest posts") {}
            }
            routerLink("/account") { link ?=>
              link.own(translations.locale.observe(locale => href = router.localizedPath("/account", locale)))
              text(i18n"Account") {}
            }
            anchor() {
              href = "https://github.com/anjunar/scala-ee-blog-projekt"
              text(i18n"Source code") {}
            }
          }
          nav {
            classes = "language-navigation"
            ariaLabel = i18n"Language"
            button("English") {
              buttonType("button")
              lang = "en"
              ariaLabel = i18n"Switch to English"
              ariaPressed = translations.locale.map(_ == BlogI18n.English)
              attr("aria-describedby", "language-switch-help")
              disabled = computed { languageNavigation.blocked() || translations.locale() == BlogI18n.English }
              onClick(_ => changeLanguage(BlogI18n.English))
            }
            button("Deutsch") {
              buttonType("button")
              lang = "de"
              ariaLabel = i18n"Switch to German"
              ariaPressed = translations.locale.map(_ == BlogI18n.German)
              attr("aria-describedby", "language-switch-help")
              disabled = computed { languageNavigation.blocked() || translations.locale() == BlogI18n.German }
              onClick(_ => changeLanguage(BlogI18n.German))
            }
          }
          paragraph {
            id = "language-switch-help"
            classes = "language-help"
            when(languageNavigation.blocked) {
              text(i18n"Finish or clear this form before switching language.") {}
            }
          }
        }
      }
      main {
        id = "main-content"
        tabIndex = -1
        viewport { child(router) {} }
      }
      footer {
        classes = "site-footer"
        text(i18n"Anjunar Blog. Built in the open.") {}
        anchor() { href = "#main-content"; text(i18n"Back to top") {} }
      }
    }
  }
}
