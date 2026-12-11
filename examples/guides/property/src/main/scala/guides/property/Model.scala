package guides.property

import java.util.UUID

import com.anjunar.scalaee.property.*

// #model
/** A model whose state lives in properties: a form binds to them, the JSON mapper and the ORM read and write them. */
final class Address:
  val street = Property("")
  val city   = Property("")

final class Customer:
  val name      = Property("")
  val addresses = ListProperty[Address]()
  val tags      = SetProperty[String]()
  def label: String = s"customer ${name.get}"
// #model

// #policy-model
final class User:
  val id       = Property(UUID.randomUUID())
  val nickName = Property("")
  val email    = Property("")
  val password = Property("")

final class Post:
  val id     = Property(UUID.randomUUID())
  val author = Property(Option.empty[User])
  val title  = Property("")
  val text   = Property("")
// #policy-model

// #containment
final class Line(val product: String):
  val order = Property(Option.empty[Order]) // the pointer to the owner, kept by the hook

final class Order:
  self =>
  val lines = ListProperty[Line]()
  lines.containment(new Containment[Line]:
    def left(line: Line): Unit    = if line.order.get.contains(self) then line.order.set(None)
    def entered(line: Line): Unit = line.order.set(Some(self))
  )
// #containment

// #profile
final class Profile:
  val id    = Property(UUID.randomUUID())
  val phone = Property("")
// #profile
