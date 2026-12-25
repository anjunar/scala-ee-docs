package com.anjunar.scalaee.docs.home

import com.anjunar.scalaee.docs.ui.Tag.tag
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.AttributeDsl.{ariaLabel, ariaLabel_=, ariaPressed, ariaPressed_=, role, role_=}
import com.anjunar.scalaee.ui.html.Button.{button, buttonType}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.Span.span
import com.anjunar.scalaee.ui.html.StyleDsl.*
import com.anjunar.scalaee.ui.html.TextComponent.text

/** Interactive benchmark explorer for the three server platforms measured on the tutorial blog (i7-14700KF, Windows 11,
  * PostgreSQL). Every value is identical to the tables in `background/platforms.md` and `tutorial/platforms.md`.
  */
final class PlatformBenchmarks extends ElementComponent {
  val tagName = "figure"

  private val selected = Property(0)

  override def compose(): Unit = {
    val active = selected.map(PlatformBenchmarks.metrics)
    render(this) {
      classes = "doc-bench"
      role = "group"
      ariaLabel = "Measured platform comparison across JVM, GraalVM Native Image, and Node.js"

      div {
        classes = "doc-bench__head"
        div {
          classes = "doc-bench__tabs"
          role = "toolbar"
          ariaLabel = "Choose a benchmark metric"
          PlatformBenchmarks.metrics.zipWithIndex.foreach { (metric, index) =>
            button(metric.tab) {
              buttonType("button")
              classes = "doc-bench__tab"
              ariaPressed = selected.map(_ == index)
              classIf("is-active", selected.map(_ == index))
              onClick(_ => selected.set(index))
            }
          }
        }
        span {
          classes = "doc-bench__direction"
          text(active.map(m => if (m.higherIsBetter) "Higher is better" else "Lower is better")) {}
        }
      }

      div {
        classes = "doc-bench__bars"
        PlatformBenchmarks.platforms.zipWithIndex.foreach { (platform, rowIndex) =>
          val datum = active.map(_.rows(rowIndex))
          div {
            classes = "doc-bench__row"
            classIf("is-best", datum.map(_.best))
            div {
              classes = "doc-bench__meta"
              span { classes = "doc-bench__platform"; text(platform.name) {} }
              span { classes = "doc-bench__sub"; text(platform.runtime) {} }
            }
            div {
              classes = "doc-bench__track"
              div {
                classes = "doc-bench__fill"
                style { css("width", datum.map(d => f"${d.percent}%.1f%%")) }
              }
            }
            div {
              classes = "doc-bench__figure"
              span { classes = "doc-bench__value"; text(datum.map(_.display)) {} }
              span { classes = "doc-bench__badge"; text(datum.map(_.callout)) {} }
            }
          }
        }
      }

      tag("figcaption") {
        classes = "doc-bench__caption"
        paragraph { classes = "doc-bench__takeaway"; text(active.map(_.takeaway)) {} }
        span { classes = "doc-bench__env"; text("Tutorial blog · i7-14700KF · Windows 11 · PostgreSQL") {} }
      }
    }
  }
}

object PlatformBenchmarks {
  private final case class Platform(name: String, runtime: String)
  private final case class Datum(display: String, percent: Double, best: Boolean, callout: String)
  private final case class Metric(tab: String, higherIsBetter: Boolean, takeaway: String, rows: Vector[Datum])

  private val platforms: Vector[Platform] = Vector(
    Platform("GraalVM Native", "native-image, Serial GC"),
    Platform("JVM", "JDK 25, Graal JIT, virtual threads"),
    Platform("Node.js", "Scala.js Wasm + JSPI, 1 event loop")
  )

  private val metrics: Vector[Metric] = Vector(
    Metric(
      tab = "Cold start",
      higherIsBetter = false,
      takeaway = "Native image reaches an open HTTP port with schema verified in 93 ms — 9.8× faster than the JVM and 4.9× faster than Node.js.",
      rows = Vector(
        Datum("93 ms", 10.2, best = true, "9.8× faster"),
        Datum("911 ms", 100.0, best = false, "baseline"),
        Datum("453 ms", 49.7, best = false, "2.0× faster")
      )
    ),
    Metric(
      tab = "Memory",
      higherIsBetter = false,
      takeaway = "Resident footprint right after boot: 35 MB in a native image versus 121 MB on Node.js and 262 MB on the JVM.",
      rows = Vector(
        Datum("35 MB", 13.4, best = true, "7.5× smaller"),
        Datum("262 MB", 100.0, best = false, "baseline"),
        Datum("121 MB", 46.2, best = false, "2.2× smaller")
      )
    ),
    Metric(
      tab = "Throughput",
      higherIsBetter = true,
      takeaway = "Post list read from PostgreSQL at 32 concurrent connections: the JVM saturates all cores with virtual threads and profile-guided JIT.",
      rows = Vector(
        Datum("12 929 req/s", 35.3, best = false, "5.8× vs Node"),
        Datum("36 618 req/s", 100.0, best = true, "16.5× vs Node"),
        Datum("2 214 req/s", 6.0, best = false, "1 event loop")
      )
    ),
    Metric(
      tab = "Latency (1 conn.)",
      higherIsBetter = false,
      takeaway = "Single-connection median latency for a database-backed post list stays well under 1 ms on all three runtimes.",
      rows = Vector(
        Datum("0.54 ms", 81.8, best = false, "+0.09 ms"),
        Datum("0.45 ms", 68.2, best = true, "fastest"),
        Datum("0.66 ms", 100.0, best = false, "+0.21 ms")
      )
    ),
    Metric(
      tab = "PBKDF2 sign-in",
      higherIsBetter = false,
      takeaway = "600 000 iterations of PBKDF2-SHA256 follow each platform's native crypto engine: OpenSSL on Node.js leads; native image trails without PGO.",
      rows = Vector(
        Datum("348 ms", 100.0, best = false, "5.4× slower"),
        Datum("134 ms", 38.5, best = false, "2.1× slower"),
        Datum("64 ms", 18.4, best = true, "OpenSSL")
      )
    )
  )
}
