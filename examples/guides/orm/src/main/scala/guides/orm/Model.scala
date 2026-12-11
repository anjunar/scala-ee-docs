package guides.orm

import java.time.Instant

import com.anjunar.scalaee.validation.constraints.{Email, NotBlank, Positive}

// #imports
import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.property.{ListProperty, Property, SetProperty}
// #imports

// #model
/** A root: its own table, with `id` and `version` from `Root`. */
final class Customer extends Root:
  @NotBlank val name = Property("")
  @Unique @Email val email = Property("")

final class Product extends Root:
  @Localized val name = Property("")          // one text per language, in one column
  val price           = Property(BigDecimal(0))

enum OrderStatus:
  case Open, Shipped, Cancelled

@Table("orders")
final class Order extends Root:
  @Required val customer   = Property(Ref.empty[Customer]) // another aggregate: only its id is stored
  val status               = Property(OrderStatus.Open)
  val note                 = Property(Option.empty[String]) // a nullable column
  val tags                 = SetProperty[String]()         // values: an array column
  @BatchSize(16) val lines = ListProperty[OrderLine]()      // owned: saved, loaded and deleted with the order
  @Generated val createdAt = Property(Instant.EPOCH)        // filled by the database, read back by the save

/** An owned entity: lives and dies with its order. */
final class OrderLine extends Entity:
  @Owner val order        = Property[Option[Order]](None) // the way back to the owner, kept by the ORM
  @Required val product   = Property(Ref.empty[Product])
  @Positive val quantity  = Property(1)
// #model
