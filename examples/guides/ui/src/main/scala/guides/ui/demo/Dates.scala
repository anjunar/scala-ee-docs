package guides.ui.demo

// #imports
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.control.calendar.Calendar
import com.anjunar.scalaee.ui.control.calendar.Calendar.*
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Button.button
import com.anjunar.scalaee.ui.html.ClassDsl.{classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text

import java.time.{DayOfWeek, LocalDate, YearMonth}
// #imports

// #calendar
final class CalendarDemo extends ElementComponent:
  val tagName = "div"

  private val chosen = Property(Option.empty[LocalDate])

  override def compose(): Unit =
    render(this) {
      val month = calendar(chosen) {
        today = LocalDate.of(2026, 12, 1)                 // what server and browser agree on
        visibleMonth = YearMonth.of(2026, 12)
      }
      div {
        classes = "demo-actions"
        Seq("en", "de", "fr").foreach { code =>
          button(code) { onClick(_ => locale_=(code)(using month)) }
        }
        button("Today") { onClick(_ => month.select(localToday())) }
      }
      paragraph {
        classes = "demo-result"
        text(chosen.map(_.fold("no day chosen")(_.toString))) {}
      }
      Rendering.afterHydration(month.todayProperty.set(localToday())) // the visitor's day
    }
// #calendar

// #booking
final class BookingDemo extends ElementComponent:
  val tagName = "div"

  private val chosen = Property(Option.empty[LocalDate])
  private val free   = Property(Set.empty[LocalDate])      // would come from the server

  override def compose(): Unit =
    render(this) {
      val month = calendar(chosen) {
        today = LocalDate.of(2026, 12, 1)
        visibleMonth = YearMonth.of(2026, 12)
        firstDayOfWeek = DayOfWeek.MONDAY
        enabled = free.map(days => (day: LocalDate) => days(day)) // which days can be chosen
        marked = free.map(days => (day: LocalDate) => days(day))   // which days carry a mark
      }
      paragraph {
        classes = "demo-result"
        text(chosen.map(_.fold("Tuesday and Thursday are free.")(day => s"Booked: $day"))) {}
      }
      Rendering.afterHydration {
        val today = localToday()
        month.todayProperty.set(today)
        month.minDateProperty.set(Some(today))
        month.maxDateProperty.set(Some(today.plusWeeks(6)))
        month.showMonth(YearMonth.from(today))
        free.set((0 to 42).map(today.plusDays(_)).filter(isFree).toSet)
      }
    }

  private def isFree(day: LocalDate): Boolean =
    day.getDayOfWeek == DayOfWeek.TUESDAY || day.getDayOfWeek == DayOfWeek.THURSDAY
// #booking
