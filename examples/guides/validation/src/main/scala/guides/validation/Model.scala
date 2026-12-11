package guides.validation

import java.time.LocalDate

import scala.annotation.StaticAnnotation

import com.anjunar.scalaee.property.{ListProperty, Property}
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.validation.spi.{ConstraintContext, ConstraintValidator}

// #imports
import com.anjunar.scalaee.validation.*
import com.anjunar.scalaee.validation.constraints.*
// #imports

// #booking
final case class Address(@NotBlank street: String, @NotBlank @Size(max = 40) city: String)

final case class Booking(
    @NotBlank @Size(max = 80) name: String,
    @NotNull start: LocalDate,
    @NotNull @GreaterThan("start") end: LocalDate, // a constraint that reads another property
    @Valid addresses: List[Address],               // cascades into each address
    @Each(Array(new NotBlank(), new Size(max = 30))) tags: List[String] // constraints on each element
)
// #booking

// #rule
/** Children travel with at least one adult: a rule in Scala code, reported on `children`. */
object ChildrenNeedAnAdult extends PropertyRule[Party, Int]:
  private val adults = dependency(_.adults) // checked by the compiler: the name and the type

  def isValid(children: Int, in: Snapshot[Party], context: ConstraintContext): Boolean =
    children == 0 || in(adults) > 0

final case class Party(@Min(0) adults: Int, @Min(0) @Satisfies(ChildrenNeedAnAdult) children: Int)
// #rule

// #custom
/** A constraint of the application's own: an annotation and its validator. */
@reflect @Constraint(validatedBy = Array(ZoneIdValidator))
final class ValidZoneId(
    val message: String = "{guides.validation.ValidZoneId.message}",
    val groups: Array[Class[?]] = Array()
) extends StaticAnnotation

object ZoneIdValidator extends ConstraintValidator[ValidZoneId, String]:
  def isValid(value: String, constraint: ValidZoneId, context: ConstraintContext): Boolean =
    scala.util.Try(java.time.ZoneId.of(value)).isSuccess

final case class Meeting(@NotBlank title: String, @ValidZoneId zone: String)
// #custom

// #groups
/** Validating `Publication` validates `Default` too. */
trait Publication extends Default

final case class Article(
    @NotBlank title: String,
    @NotBlank(groups = Array(classOf[Publication])) teaser: String // only checked when publishing
)
// #groups

// #composed
/** Three constraints under one name. */
@reflect @NotBlank @Size(min = 3, max = 20) @Pattern(regexp = "[a-z0-9_]+")
@Constraint(validatedBy = Array())
final class Username(
    val message: String = "{guides.validation.Username.message}",
    val groups: Array[Class[?]] = Array()
) extends StaticAnnotation

final case class Account(@Username login: String)
// #composed

// #form
/** A form's model: its fields are properties, which live validation observes. */
final class SignUp:
  @NotBlank @Size(max = 40) val name = Property("")
  @Email @NotBlank val email         = Property("")
  @Size(min = 1) val interests       = ListProperty[String]()
// #form
