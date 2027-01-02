# Charts

A chart shows rows as bars, as lines, or as both in one picture. It follows its data: when a row changes, the bar grows. The
server draws it already, it takes any width without a program, and its texts stay text.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Charts.scala#imports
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
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/charts "component: ui/chart")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Charts.scala#chart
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
```

The rows come first, a `ListProperty` or any `Property` of a `Seq`. `xAxis` says where a row stands, and each series what is
measured there. The compiler checks `_.month` and `_.revenue` against `Sale`. A chart with bar series alone is a bar chart, one with
line series alone is a line chart, and the order in the block is the order of the colours.

The module is `scala-ee-ui-browser-charts`, and the chart's [style sheet](#size-and-colours) belongs to it.

## Bars

[▶ Live example](https://docs.anjunar.com/en/guides/ui/charts#bars "component: ui/bars")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Charts.scala#bars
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
```

Several series of bars stand beside each other. A bar begins at zero, and one below zero goes down, so the axis of a chart with
bars has the zero in it. Each row gets a band of its own, also where the x axis has numbers or days.

`onPick` hears of the place that somebody clicks, or chooses by Enter or the space bar. A `ChartSlot` has the `index`, the
`item`, which is the row, its `label`, and the `values` of all series there.

## Lines

[▶ Live example](https://docs.anjunar.com/en/guides/ui/charts#lines "component: ui/lines")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Charts.scala#lines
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
```

What `xAxis` selects decides the axis, as long as the chart has no bars:

| `xAxis` selects | The axis |
|---|---|
| a `String`, a `Boolean`, a value of an enum | a band for each row |
| a number | a line of numbers, with round ticks |
| a `LocalDate`, `LocalDateTime` or `Instant` | a line of time, with ticks at days, months or hours. An `Instant` is shown in UTC |

The rows are drawn in the order they have; the chart does not sort them. A value is any number or an `Option` of one. `None` and `NaN`
are a gap in the line, unless `connectGaps` says otherwise.

`Curve.Linear` goes straight from point to point, `Curve.Step` keeps a value until the next one, and `Curve.Smooth` is round
without showing a height or a depth that the data does not have.

## Data that arrives

[▶ Live example](https://docs.anjunar.com/en/guides/ui/charts#data-that-arrives "component: ui/live-chart")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Charts.scala#live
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
```

A chart has no source of its own. It follows its `Property`, and whatever fills that makes the chart live: a timer as here, a
[WebSocket](../websocket/index.md), or an event stream of a [REST contract](server-calls.md). Changes that one handler makes
together are drawn once. In [Scala EE Remote](remote.md#a-chart-of-live-data) the chart is on the server, beside the database, and
a changed bar is one short message to the browser.

A chart that is not written to costs nothing. The tooltip, the mark under the pointer and every change of size are the style
sheet's, so none of them calls your program.

## Settings

| Where | Setting | Default | Meaning |
|---|---|---|---|
| chart | `caption` | none | the title, and the chart's name for a screen reader |
| chart | `legendPosition` | `LegendPosition.Bottom` | or `Top`, `Right`, `Hidden` |
| chart | `emptyText` | "No data" | what stands there without rows |
| chart | `maxSlots` | 100 | on a line of numbers or time: at most so many places have a tooltip and can be picked |
| axis | `axisTitle` | none | what is measured, and in what |
| axis | `tickFormat` | plain | the text of a tick, a function of the value |
| axis | `tickCount` | 5 | about how many ticks; round values come first |
| axis | `gridLines` | on for y | the lines behind the data |
| axis | `axisLabels` | on | off for a small chart in a tile |
| y axis | `axisMin`, `axisMax` | from the data | fixed ends |
| y axis | `includeZero` | on with bars | whether the axis has the zero in it |
| x axis | `bandPadding` | 0.2 | the part of a band that stays free, up to 0.9 |
| series | `seriesVisible` | on | a holder here makes a box that shows and hides it |
| series | `valueFormat` | as the y axis | the text of a value in the tooltip |
| series | `seriesColor`, `seriesClass` | from the design | a colour of its own, or a class for the style sheet |
| line | `curve` | `Curve.Linear` | see [above](#lines) |
| line | `markers` | on up to 30 rows | dots on the line |
| line | `connectGaps` | off | whether the line goes on over a gap |
| line | `maxPoints` | 1000 | with more rows the line is drawn with fewer points, chosen so that its shape stays |

Every setting takes a holder too, such as a `Property`, and the chart follows that as well. The names of the series, the titles and the
caption may be [translatable messages](i18n.md). What the chart says itself is in `ChartTexts`, in English and, with
`ChartTexts.translations` in your catalogue, in German.

A chart draws at most 500 bars. With more it shows the first ones and says so below the picture: that many bars are a
[table](table.md), or sums of them a better chart.

## Size and colours

A chart places its parts by a style sheet, without which it has no layout. Take
[`Chart.css`](https://github.com/anjunar/scala-ee-docs/blob/master/app/web/ui/control/Chart.css) as
[every other component's](styling.md). Its first half is the layout, its second the look, for you to change.

A chart is as wide as its place and 20 rem high. Your style sheet says otherwise, `.sales .ui-chart { height: 12rem; }`. When it gets
narrow, every second text of the x axis goes, then every second of those that are left.

The series take the tokens `--color-chart-1` to `--color-chart-8`, in their order. All four designs have them, for light and dark,
chosen so that neighbours differ for a colour-blind reader too and each stands out from the page. Lines also differ by their
pattern. A hidden series keeps its colour and its place in the order, so nothing changes its colour because something else went.

## By key, and read aloud

A chart is one stop of the Tab key. The arrow keys go from place to place, Home and End to the first and the last, and the tooltip comes
along. Each place has its values as its name, and a sentence before them says what the chart is about, so a screen reader reads
numbers and not a picture.

In the HTML from the server all of this is there already. Without JavaScript the chart is drawn, and its tooltips work.

## Testing

What a chart shows is in its markup. A test [without a browser](testing.md) reads the names of the places, such as
`Jun: Revenue 151, Plan 140`:

```scala src=guides/ui/src/test/scala/guides/ui/ChartSuite.scala#chart
private def places(page: TestElement): Seq[String] =
  page.find("div").filter(_.classNames.contains("ui-chart-slot")).flatMap(_.attribute("aria-label"))

test("the chart follows a sale"):
  val page = mounted(new ChartDemo)
  assertEquals(places(page).last, "Jun: Revenue 151, Plan 140")
  page.find("button").head.fireClick()
  assertEquals(places(page).last, "Jun: Revenue 161, Plan 140")
```

<!-- pages: written by docsSync -->

---

[← Virtual list](virtual-list.md) · [Contents](../../SUMMARY.md) · [Calling the server →](server-calls.md)
