package com.anjunar.scalaee.docs.ui

import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, role, role_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.router.RouterLink.routerLink

/** Verified engineering proof strip shown on the home page: every number comes directly from the family's measurements
  * in the background and family pages.
  */
final class HomeMetrics(mount: DocsMount) extends ElementComponent {
  val tagName = "section"

  override def compose(): Unit =
    render(this) {
      classes = "doc-metrics"
      role = "region"
      ariaLabel = "Key architecture and benchmark numbers"
      div {
        classes = "doc-metrics__grid"
        HomeMetrics.items.foreach { item =>
          routerLink(mount.href(item.target), activeClass = "is-within") {
            classes = "doc-metric"
            span { classes = "doc-metric__value"; text(item.value) {} }
            span { classes = "doc-metric__label"; text(item.label) {} }
            span { classes = "doc-metric__detail"; text(item.detail) {} }
          }
        }
      }
    }
}

object HomeMetrics {
  private final case class Metric(value: String, label: String, detail: String, target: String)

  private val items: Vector[Metric] = Vector(
    Metric("93 ms", "Native startup", "35 MB RSS, zero reachability JSON", "/background/platforms#what-was-measured"),
    Metric("36.6k/s", "JVM throughput", "JDK 25 virtual threads, 32 conn.", "/background/platforms#what-was-measured"),
    Metric("13", "Composable libraries", "Adopt CDI alone or the whole stack", "/start/family#the-members"),
    Metric("0", "Runtime reflection", "Closed-world TASTy build metadata", "/background/decisions#reflection-at-build-time")
  )
}
