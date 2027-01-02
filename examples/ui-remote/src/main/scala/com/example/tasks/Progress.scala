package com.example.tasks

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.chart.CartesianChart.{caption, caption_=, cartesianChart, legendPosition, legendPosition_=}
import com.anjunar.scalaee.ui.chart.ChartAxis.xAxis
import com.anjunar.scalaee.ui.chart.ChartSeries.barSeries
import com.anjunar.scalaee.ui.chart.LegendPosition
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.Heading.heading
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.remote.RemoteUi.later

// #chart
final case class Group(state: String, tasks: Int)

/** How far everybody is: whoever adds or ticks a task, in whatever window, moves the bars of this one. */
final class Progress(tasks: Tasks, found: Seq[Group]) extends ElementComponent:
  val tagName = "section"

  private val groups = Property(found)

  override def compose(): Unit =
    own(tasks.onChange(() => later(groups.set(tasks.groups))(using this)))

    render(this) {
      heading(1) { text("How far are we?") {} }
      cartesianChart(groups) {
        caption = "Tasks by state"
        legendPosition = LegendPosition.Hidden
        xAxis(_.state) {}
        barSeries("Tasks", _.tasks) {}
      }
    }
// #chart
