package com.anjunar.blog.model

import com.anjunar.scalaee.json.mapper.annotation.{JsonAlways, JsonProperty}
import com.anjunar.scalaee.orm.Transient
import com.anjunar.scalaee.reflection.annotation.reflect

// #linked
/** A link of an answer (`$links`): what the caller may do next, and how. A browser follows only the links an answer
  * carries, so an action it does not see is one it may not take.
  */
@reflect
final case class Link(
    @JsonProperty rel: String,
    @JsonProperty url: String,
    @JsonProperty method: String = "GET"
)

/** An answer with its links. They are never stored, and the server's mapper ignores them on input. */
@reflect
trait Linked:

  @Transient
  @JsonProperty("$links")
  @JsonAlways
  var links: Vector[Link] = Vector.empty

  def link(rel: String): Option[Link] = links.find(_.rel == rel)
// #linked

/** One page of a list: the rows, how many there are in all, and the links to the neighbouring pages. */
@reflect
final case class Page[E](
    @JsonProperty rows: Vector[E],
    @JsonProperty size: Long
) extends Linked
