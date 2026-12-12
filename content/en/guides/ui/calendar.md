# Calendar

The calendar shows a month and holds a day. Which days can be chosen is the application's decision, and so is which days
carry a mark.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Dates.scala#imports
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
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/calendar "component: ui/calendar")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Dates.scala#calendar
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
```

The chosen day is a `Property[Option[LocalDate]]` that you pass in. Set it, and the calendar shows it. For a date in a form
without a calendar, the browser's own field does: [`inputType = "date"`](forms.md#the-controls).

The month always has six weeks. The page below it therefore does not jump from month to month.

## Today, on the server and in the browser

The server and the visitor may live in different days. The calendar takes today from the clock of the machine that renders, so
a page rendered on the server at midnight can differ from the one the browser expects. The examples give both sides the same
day, and take the visitor's own with `Rendering.afterHydration`. Where the page is
[rendered](rendering.md) only in the browser, you need none of it.

## Days that can be chosen

[▶ Live example](https://docs.anjunar.com/en/guides/ui/calendar#days-that-can-be-chosen "component: ui/booking")

```scala src=guides/ui/src/main/scala/guides/ui/demo/Dates.scala#booking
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
```

A day can be chosen when it lies between `minDate` and `maxDate` and `enabled` agrees. `marked` draws the dot, and means what
you want it to mean. Both take a function, or a holder of one: here the set of free days arrives later, and the calendar
follows. `showMonth`, `showPreviousMonth` and `showNextMonth` turn the pages.

To load what is free month by month, watch the month:

```scala src=guides/ui/src/main/scala/guides/ui/Pieces.scala#free-days
def loadFreeDays(
    month: Calendar,
    free: Property[Set[LocalDate]],
    load: YearMonth => Future[Set[LocalDate]]
)(using ExecutionContext): Unit =
  month.own(month.visibleMonthProperty.observe { shown =>
    load(shown).foreach(days => if month.visibleMonthProperty.get == shown then free.set(days))
  })
```

The question before `free.set` drops an answer for a month that the visitor has already left.

## Languages

`locale = "de"` takes the names of months and days from the browser's `Intl`, on the server from Node.js, so no language has to
be shipped. To follow the [language of the page](i18n.md), set it when the language changes. The labels of the two arrows are
`previousMonthLabel` and `nextMonthLabel`.

`format` takes a `CalendarFormat` of your own, with four methods: the month, the short and the long name of a weekday, and the
full date that a screen reader announces.

## Settings

| Setting | Meaning |
|---|---|
| `today` | the day with the frame |
| `visibleMonth` | a `YearMonth` |
| `firstDayOfWeek` | `DayOfWeek.MONDAY` |
| `minDate`, `maxDate` | the first and the last day that can be chosen |
| `enabled`, `marked` | `LocalDate => Boolean`, or a holder of it |
| `locale`, `format` | the names |

## Keys

| Key | Goes to |
|---|---|
| arrows | the day beside it, the week above or below |
| Home, End | the start and the end of the week |
| Page Up, Page Down | the month before and after; with Shift, the year |
| Enter, Space | chooses the day |

The whole calendar is one stop of the Tab key, as the pattern for date grids asks.

<!-- pages: written by docsSync -->

---

[← Image cropper](image-cropper.md) · [Contents](../../SUMMARY.md) · [Tabs →](tabs.md)
