package guides.ui.demo

import com.anjunar.scalaee.ui.component.AbstractComponent

/** The live examples of the UI guides, by the name a page places them with. */
object Demos:
  val all: Map[String, () => AbstractComponent] = Map(
    "ui/counter"    -> (() => new CounterDemo),
    "ui/basket"     -> (() => new BasketDemo(new Basket)),
    "ui/card"       -> (() => new CardDemo),
    "ui/lifetime"   -> (() => new LifetimeDemo),
    "ui/context"    -> (() => new ContextDemo),
    "ui/attributes" -> (() => new AttributesDemo),
    "ui/styles"     -> (() => new StylesDemo),
    "ui/tag"        -> (() => new TagDemo),
    "ui/button"     -> (() => new ButtonDemo),
    "ui/pointer"    -> (() => new PointerDemo),
    "ui/save"       -> (() => new SaveDemo),
    "ui/boxes"      -> (() => new BoxesDemo),
    "ui/drawer"     -> (() => new DrawerDemo),
    "ui/image"      -> (() => new ImageDemo),
    "ui/when"       -> (() => new WhenDemo),
    "ui/list"       -> (() => new ListDemo),
    "ui/keyed"      -> (() => new KeyedDemo),
    "ui/votes"      -> (() => new VotesDemo),
    "ui/dynamic"    -> (() => new DynamicDemo),
    "ui/routes"     -> (() => new RouteFinder),
    "ui/languages"  -> (() => new LanguagesDemo),
    "ui/notifications" -> (() => new NotificationsDemo),
    "ui/window"     -> (() => new WindowDemo),
    "ui/kept-window" -> (() => new KeptWindowDemo),
    "ui/overlay"    -> (() => new OverlayDemo),
    "ui/window-size" -> (() => new WindowSize),
    "ui/design"     -> (() => new DesignDemo),
    "ui/token"      -> (() => new TokenDemo)
  )
