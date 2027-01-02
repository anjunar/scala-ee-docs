package guides.ui

import com.anjunar.scalaee.ui.browser.testkit.{TestElement, TestRender, TestRoot}
import com.anjunar.scalaee.ui.component.AbstractComponent
import guides.ui.demo.*

/** The charts of their page: what each says, and what it says after its data has changed. */
class ChartSuite extends munit.FunSuite:

  private def mounted(chart: AbstractComponent): TestElement =
    val root = new TestRoot()
    TestRender.mount(chart, root)
    root.element

  // #chart
  private def places(page: TestElement): Seq[String] =
    page.find("div").filter(_.classNames.contains("ui-chart-slot")).flatMap(_.attribute("aria-label"))

  test("the chart follows a sale"):
    val page = mounted(new ChartDemo)
    assertEquals(places(page).last, "Jun: Revenue 151, Plan 140")
    page.find("button").head.fireClick()
    assertEquals(places(page).last, "Jun: Revenue 161, Plan 140")
  // #chart
