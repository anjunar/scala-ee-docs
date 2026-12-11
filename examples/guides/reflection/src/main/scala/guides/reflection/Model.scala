package guides.reflection

import com.anjunar.scalaee.reflection.PrivateAccess
import com.anjunar.scalaee.reflection.annotation.*

// #greeting
final class Greeting(val language: String, var text: String):
  def greet(name: String, punctuation: String = "!"): String = s"$text, $name$punctuation"
// #greeting

// #order
open class Entity(val id: Long):
  val createdBy: String = "system"
  def label: String     = s"entity $id"

trait Timestamped:
  val created: Long = 0L

class Article(val title: String, val body: String, id: Long) extends Entity(id), Timestamped:
  override def label: String = s"article $title"
// #order

// #annotation
/** A framework's annotation: `@reflect` gives its uses typed instances. */
@reflect final class Table(val name: String = "") extends scala.annotation.StaticAnnotation

@Table("users") final class User(val name: String)
@Table final class Role(val name: String)
// #annotation

// #case-class
final case class Address(street: String, city: String)
// #case-class

// #private
final class Counter derives PrivateAccess:
  private var count: Int = 0
  def increment(): Unit  = count += 1
// #private
