package guides.json

import java.time.LocalDate
import java.util.UUID

import com.anjunar.scalaee.validation.constraints.{Email, NotBlank}

// #imports
import com.anjunar.scalaee.json.mapper.annotation.*
import com.anjunar.scalaee.property.*
// #imports

// #model
final class Address:
  val street = Property("")
  val city   = Property("")

final class Customer:
  @JsonId val id     = Property(UUID.randomUUID()) // the identity: always written, matches objects on input
  @NotBlank val name = Property("")
  @Email val email   = Property("")
  val home           = Property(Address())
  val tags           = ListProperty[String]()
  val version        = Property(0L)
  val label: ReadOnlyProperty[String] = computed(s"${name()} <${email()}>") // written, never read back
// #model

// #constructor
/** A class of constructor `var`s with defaults, as a browser's model often is. */
final class Person(
    @JsonId var id: UUID = UUID.randomUUID(),
    var name: String = "",
    var born: Option[LocalDate] = None,                 // java.time: the module -time
    @JsonProperty("e_mail") var email: Option[String] = None,
    @JsonIgnore var secret: String = ""                 // neither written nor read
)
// #constructor

// #library
/** Stands in for a class of a library, which one cannot annotate. */
final case class Link(rel: String, href: String, cacheKey: String = "")
// #library

// #blog
final class User:
  @JsonId val id = Property(UUID.randomUUID())
  val nickName   = Property("")
  val email      = Property("")
  val password   = Property("")

final class Tag:
  @JsonId val id = Property(UUID.randomUUID())
  val label      = Property("")

final class Post:
  @JsonId val id = Property(UUID.randomUUID())
  val author     = Property[Option[User]](None)
  val title      = Property("")
  val text       = Property("")
  val tags       = ListProperty[Tag]()
// #blog
