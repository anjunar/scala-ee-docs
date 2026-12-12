package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.component.AbstractComponent
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaExpanded, ariaExpanded_=, ariaLabel, ariaLabel_=}
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.Drawer
import com.anjunar.scalaee.ui.html.Drawer.{drawer, drawerContent, drawerNavigation, drawerWidth, drawerWidth_=}
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.HBox.hbox
import com.anjunar.scalaee.ui.html.Nav.nav
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.StyleDsl.*
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.VBox.vbox
// #imports

// #boxes
final class BoxesDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      vbox {                                             // children below each other
        style { gap = "12px" }
        hbox {                                           // children beside each other
          style { gap = "12px"; alignItems = "center" }
          tile("one")
          tile("two")
          tile("three")
        }
        tile("below")
      }
    }

  private def tile(name: String)(using AbstractComponent): Unit =
    div { classes = "demo-tile"; text(name) {} }
// #boxes

// #drawer
final class DrawerDemo extends ElementComponent:
  val tagName = "div"

  override def compose(): Unit =
    render(this) {
      classes = "demo-stage"
      drawer {
        val panel = summon[Drawer]
        drawerWidth = "220px"
        drawerNavigation {                               // what slides in
          nav {
            classes = "demo-stack"
            ariaLabel = "Rooms"
            Seq("Kitchen", "Library", "Garden").foreach { room =>
              button(room) { onClick(_ => panel.openProperty.set(false)) }
            }
          }
        }
        drawerContent {                                  // what it slides over
          div {
            classes = "demo-stack"
            button("Rooms") {
              ariaExpanded = panel.openProperty
              onClick(_ => Drawer.toggle())
            }
            paragraph { text("The page below the drawer.") {} }
          }
        }
      }
    }
// #drawer
