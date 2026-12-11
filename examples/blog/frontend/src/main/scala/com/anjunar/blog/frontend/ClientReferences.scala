package com.anjunar.blog.frontend

import com.anjunar.scalaee.json.mapper.spi.{EntityResolver, ReferenceRequest, Resolution}
import com.anjunar.scalaee.orm.Ref
import com.anjunar.scalaee.property.resolution.LogicalProperty
import com.anjunar.scalaee.reflection.Type
import java.util.UUID
import scala.util.Try

/** How the browser reads the references in the server's answers: `{"id": …}` at a member typed `Ref[T]` is a reference
  * to that identity, never loaded, since a client has no session to find its target in. The ORM's client mapper reads
  * references through the resolver's rounds, and the mapper's default resolver answers them `reference-not-found`.
  * Any other object is read as the default does: the one the target holds, else a new one.
  */
object ClientReferences extends EntityResolver {

  def resolve(requests: Seq[ReferenceRequest]): Seq[Resolution] = requests.map { request =>
    request.held match {
      case Some(held)                     => Resolution.Existing(held)
      case None if atReference(request) =>
        uuid(request.id).fold(Resolution.Refused("not an identity"))(id => Resolution.Existing(Ref(id)))
      case None                           => Resolution.New
    }
  }

  private def atReference(request: ReferenceRequest): Boolean = request.property.exists {
    case scalar: LogicalProperty.Scalar[?] => isRef(scalar.valueType)
    case list: LogicalProperty.ListOf[?]   => isRef(list.elementType)
    case set: LogicalProperty.SetOf[?]     => isRef(set.elementType)
    case plain: LogicalProperty.Plain[?]   => isRef(plain.valueType)
    case _                                 => false
  }

  private def isRef(tpe: Type): Boolean = tpe.classSymbol.exists(_.fullName == "com.anjunar.scalaee.orm.Ref")

  private def uuid(id: Any): Option[UUID] = id match {
    case value: UUID   => Some(value)
    case text: String  => Try(UUID.fromString(text)).toOption
    case _             => None
  }
}
