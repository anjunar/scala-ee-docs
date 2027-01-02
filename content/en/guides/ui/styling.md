# Styles

Scala EE UI emits semantic `ui-…` class names with zero hard-coded CSS. Bring your own stylesheet, or start
from the one of this site: four complete light/dark design systems in plain CSS files, without a build step.

Copy the directory [`app/web/ui`](https://github.com/anjunar/scala-ee-docs/tree/master/app/web/ui) of this site's repository
(MIT) to your application's stylesheets, and add the icon font:

```sh
npm install @fontsource/material-icons
```

```css
@import "./ui/index.css";
@import "@fontsource/material-icons";
```

The second line is the icon font. The stylesheets have the rules for it, and leave the font file to you. Nothing here is
required: without the stylesheets the components work, and look the way your own rules make them look. What you copied is
yours: change it, or keep only the files of the components you use.

## Designs

[▶ Live example](https://docs.anjunar.com/en/guides/ui/styling#designs "component: ui/design")

The buttons switch this whole page until you leave it. A design is chosen by two attributes of `<html>`:

```html
<html data-design="flora" data-color-scheme="dark">
```

| Design | Character |
|---|---|
| `atlas` | precise and calm: ink blue and copper, small corners, clearly separate surfaces |
| `flora` | editorial and warm: large serif titles, paper white, rosewood and berry |
| `terra` | grounded and clear: heavy titles, warm graphite, brass and a muted green |
| `ember` | direct: fir green, warm paper and copper, thin rules, small monospaced labels |

Without the attributes the page is `atlas` and light. To remember what a visitor chose, set them in a small script in the
head, before the first paint; this site does it that way for its own light and dark
([`theme.js`](https://github.com/anjunar/scala-ee-docs/blob/master/app/web/theme.js)).

A switch in Scala needs nothing but the two attributes:

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Styling.scala#imports
import com.anjunar.scalaee.property.{Property, Subscription}
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaPressed, ariaPressed_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.StyleDsl.*
import com.anjunar.scalaee.ui.html.TextComponent.text
import org.scalajs.dom
```

</details>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Styling.scala#design
/** Switches the design of the whole document, and puts the one before back when it goes away. */
final class DesignDemo extends ElementComponent:
  val tagName = "div"

  private val design = Property("")
  private val scheme = Property("")

  override def compose(): Unit =
    render(this) {
      choice(design, "data-design", Seq("atlas", "flora", "terra", "ember"))
      choice(scheme, "data-color-scheme", Seq("light", "dark"))
    }

  private def choice(chosen: Property[String], attribute: String, values: Seq[String])(using
      AbstractComponent
  ): Unit =
    div {
      classes = "demo-actions"
      values.foreach { value =>
        button(value) {
          ariaPressed = chosen.map(_ == value)
          onClick { _ =>
            if chosen.get.isEmpty then restoreLater(attribute)
            dom.document.documentElement.setAttribute(attribute, value)
            chosen.set(value)
          }
        }
      }
    }

  private def restoreLater(attribute: String): Unit =
    val root   = dom.document.documentElement
    val before = Option(root.getAttribute(attribute))
    own(Subscription.onClose {
      before.fold(root.removeAttribute(attribute))(root.setAttribute(attribute, _))
    })
```

## Tokens

A design is a set of custom properties, and the components take their colours, faces and distances from them. Change one for
the whole page on `:root`, or for a part of it on an element:

[▶ Live example](https://docs.anjunar.com/en/guides/ui/styling#tokens "component: ui/token")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Styling.scala#token
final class TokenDemo extends ElementComponent:
  val tagName = "div"

  private val hue = Property(210)

  override def compose(): Unit =
    render(this) {
      div {
        classes = "demo-actions"
        Seq("Blue" -> 210, "Green" -> 150, "Plum" -> 320).foreach { (name, value) =>
          button(name) { onClick(_ => hue.set(value)) }
        }
      }
      div {
        classes = "demo-box"
        style {                             // a token, for this element and what is below it
          css("--color-interactive", hue.map(h => s"hsl($h 60% 35%)"))
          height = "6rem"
        }
        text(hue.map(h => s"hue $h")) {}
      }
    }
```

| Tokens | For |
|---|---|
| `--color-canvas`, `--color-surface`, `--color-elevated`, `--color-border` | the page, what lies on it, what lies above that |
| `--color-text-primary`, `--color-text-secondary`, `--color-text-muted` | text |
| `--color-interactive`, `--color-interactive-hover`, `--color-on-interactive` | links, buttons, what is chosen |
| `--color-focus`, `--color-selection` | the ring around the focus, marked text |
| `--color-success`, `--color-warning`, `--color-error`, `--color-information` | the four kinds of message |
| `--color-chart-1` to `--color-chart-8` | the series of a [chart](charts.md), in their order |
| `--font-interface`, `--font-reading`, `--font-code`, `--font-heading` | faces |
| `--text-h1` … `--text-h6`, `--text-body`, `--text-small` | sizes |
| `--space-1` … `--space-8`, `--radius-control`, `--radius-surface` | distances and corners |
| `--duration-response`, `--ease-response` | movement |

Some rules of the stylesheets use a second set, `--aj-…`, which is derived from the first on `:root`. A token changed on `:root`
changes both; one changed further down reaches only the rules that use it directly.

## Your own rules

The stylesheets use cascade layers, in this order: `reset`, `patterns`, `designs`, `utilities`, `invariants`. Rules of
`patterns` give the components their shape, a design may override them, and `invariants` keeps the focus visible and
respects a visitor who asked for less motion.

```css
@layer patterns {
  .shop-toolbar { display: flex; gap: var(--space-3); padding: var(--space-4); }
}
```

Application rules in `patterns` stay below the design. A rule outside every layer wins over all of them, which is right for
the one exception and wrong as a habit.

| Belongs into | What |
|---|---|
| the stylesheet | how things look, and how a page is laid out |
| `style { … }` in a component | a value known only at run time: a measured width, the position of a window |
| `classIf(name, holder)` | the state a rule depends on |

## The classes of the components

| Component | Classes |
|---|---|
| link of the router | `ui-link`, and `active` on the current page |
| [layout](layout.md) | `vbox`, `hbox`, `ui-drawer` |
| [window](windows.md) | `ui-window`, `ui-window__header`, `ui-window__title`, `ui-window__container` |
| [field](forms.md) | `ui-input-container`; its label and its line have `focus`, `dirty`, `invalid` |
| [combo box](combo-box.md) | `ui-combo-box`, `ui-combo-box__value`, `ui-combo-box__dropdown`, `ui-combo-box__item` |
| [tabs](tabs.md), [calendar](calendar.md), [carousel](carousel.md) | `ui-tabs`, `ui-calendar`, `ui-carousel` and what is below them |
| [table](table.md), [grid](data-grid.md), [list](virtual-list.md) | `ui-table-view`, `ui-data-grid`, `ui-virtual-list` and what is below them |
| [chart](charts.md) | `ui-chart` and what is below it; `ui-chart-s1` to `ui-chart-s8` for the series |

Parts are named `block__part`, variants `block--variant`. The browser's inspector shows them, and there is one
stylesheet per component, which is the reference.

<!-- pages: written by docsSync -->

---

[← Windows and notifications](windows.md) · [Contents](../../SUMMARY.md) · [Testing →](testing.md)
