package guides.ui

import com.anjunar.scalaee.property.{Property, ReadOnlyProperty, Subscription}
import com.anjunar.scalaee.property.resolution.PropertyResolver
import com.anjunar.scalaee.ui.component.{AbstractComponent, UiThread}
import com.anjunar.scalaee.ui.control.calendar.Calendar
import com.anjunar.scalaee.ui.control.data.RemoteListProperty
import com.anjunar.scalaee.ui.forms.FormSupport
import com.anjunar.scalaee.validation.spi.MessageCatalog

import java.time.{LocalDate, YearMonth}
import scala.concurrent.{ExecutionContext, Future}
import scala.concurrent.duration.*

/** Short pieces the pages quote, which are no example of their own. */
object Pieces:
  // #form-messages
  /** Called in the root component: the forms below it know these messages too. */
  def formMessages(catalogs: MessageCatalog*)(using AbstractComponent): Unit =
    val validator = FormSupport.validatorFactory(catalogs*).validator
    FormSupport.context.provide(FormSupport(PropertyResolver(), Some(validator), catalogs))
  // #form-messages

  // #free-days
  def loadFreeDays(
      month: Calendar,
      free: Property[Set[LocalDate]],
      load: YearMonth => Future[Set[LocalDate]]
  )(using ExecutionContext): Unit =
    month.own(month.visibleMonthProperty.observe { shown =>
      load(shown).foreach(days => if month.visibleMonthProperty.get == shown then free.set(days))
    })
  // #free-days

  // #search
  final case class Search(word: String, offset: Int = 0)

  def searchFor(words: ReadOnlyProperty[String], results: RemoteListProperty[String, Search])(using
      component: AbstractComponent
  ): Unit =
    var waiting = Subscription.empty
    component.own(words.onChange { (_, word) =>
      waiting.close()                                                   // the visitor types on
      waiting = UiThread.schedule(250.millis)(results.reload(Search(word)))
    })
  // #search
