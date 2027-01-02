package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.{ListProperty, Property, Subscription, computed}
import com.anjunar.scalaee.ui.chart.CartesianChart.*
import com.anjunar.scalaee.ui.chart.ChartAxis.*
import com.anjunar.scalaee.ui.chart.ChartSeries.*
import com.anjunar.scalaee.ui.chart.{ChartSlot, Curve, LegendPosition}
import com.anjunar.scalaee.ui.component.UiThread
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text

import java.time.LocalDate
import scala.concurrent.duration.DurationInt
// #imports

// #chart
final case class Sale(month: String, revenue: Double, plan: Double)

final class ChartDemo extends ElementComponent:
  val tagName = "div"

  private val sales = ListProperty(
    Sale("Jan", 82, 90), Sale("Feb", 95, 100), Sale("Mar", 120, 110),
    Sale("Apr", 110, 120), Sale("May", 134, 130), Sale("Jun", 151, 140)
  )

  override def compose(): Unit =
    render(this) {
      cartesianChart(sales) {
        caption = "Revenue and plan by month"
        xAxis(_.month) {}
        yAxis { axisTitle = "Thousand euros" }
        barSeries("Revenue", _.revenue) {}
        lineSeries("Plan", _.plan) { curve = Curve.Smooth }
      }
      div {
        classes = "demo-actions"
        button("Sell more in June") {
          onClick(_ => sales.update(5, sales(5).copy(revenue = sales(5).revenue + 10)))
        }
      }
    }
// #chart

// #bars
final case class Region(name: String, before: Double, now: Double)

final class BarsDemo extends ElementComponent:
  val tagName = "div"

  private val regions = Property(Vector(Region("North", 12, -5), Region("East", -8, 14), Region("South", 20, 3), Region("West", -3, 11)))
  private val chosen  = Property(Option.empty[ChartSlot[Region]])

  override def compose(): Unit =
    render(this) {
      cartesianChart(regions) {
        caption = "Results by region"
        legendPosition = LegendPosition.Top
        xAxis(_.name) {}
        yAxis { tickFormat = (value: Double) => s"${value.toInt} %" }
        barSeries("2025", _.before) {}
        barSeries("2026", _.now) {}
        onPick(slot => chosen.set(Some(slot)))             // a click, Enter or the space bar
      }
      paragraph {
        classes = "demo-result"
        text(chosen.map(_.fold("Choose a region.")(slot => s"${slot.label}: ${slot.values.map(_.text).mkString(", ")}"))) {}
      }
    }
// #bars

// #lines
final case class Day(date: LocalDate, visitors: Option[Int], orders: Int)

final class LinesDemo extends ElementComponent:
  val tagName = "div"

  private val days = Property(Vector.tabulate(45) { index =>
    val wave = (math.sin(index / 5.0) * 30).toInt
    Day(
      LocalDate.of(2026, 3, 1).plusDays(index),
      Option.when(index < 18 || index > 22)(120 + index + wave), // the counter was broken for five days
      40 + index / 3 - wave / 3
    )
  })

  override def compose(): Unit =
    render(this) {
      cartesianChart(days) {
        caption = "Visitors and orders"
        xAxis(_.date) {}
        lineSeries("Visitors", _.visitors) { curve = Curve.Smooth }
        lineSeries("Orders", _.orders) { curve = Curve.Step }
      }
    }
// #lines

// #live
final case class Load(second: Int, percent: Double)

final class LiveChartDemo extends ElementComponent:
  val tagName = "div"

  private val samples = ListProperty(Vector.tabulate(40)(sample)*)
  private val timer   = Property(Option.empty[Subscription])

  private def sample(second: Int) = Load(second, 45 + 30 * math.sin(second / 4.0) + 12 * math.sin(second * 1.7))

  private def measure(): Unit =
    samples.add(sample(samples(samples.size - 1).second + 1))
    samples.removeAt(0)                                    // forty values, the last ones

  override def compose(): Unit =
    render(this) {
      cartesianChart(samples) {
        caption = "Load of a server, in percent"
        legendPosition = LegendPosition.Hidden
        xAxis(_.second) { axisTitle = "Seconds" }
        yAxis { axisMin = 0; axisMax = 100 }
        lineSeries("Load", _.percent) { markers = false }
      }
      div {
        classes = "demo-actions"
        button(computed(if timer().isEmpty then "Start" else "Stop")) {
          onClick { _ =>
            timer.get match
              case Some(running) => running.close(); timer.set(None)
              case None          => timer.set(Some(UiThread.interval(1.second)(measure())(using this)))
          }
        }
      }
    }
// #live
