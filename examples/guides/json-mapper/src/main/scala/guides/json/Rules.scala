package guides.json

import java.util.UUID

import com.anjunar.scalaee.property.policy.*

/** Who is asking. */
final case class Caller(user: Option[UUID])

object Access extends PolicyDsl[Caller, UUID]:
  def principal(caller: Caller): Option[UUID] = caller.user

import Access.*

// #rules
object Rules:
  val users = rules[User] { u =>
    ownedBy(u.id)
    readable(u.id)
    readable(u.nickName); writable(u.nickName, owner)
    readable(u.email, owner); writable(u.email, owner)
    writable(u.password, owner) // written by its owner, read by nobody: never in a document
  }

  val posts = rules[Post] { p =>
    ownedBy(p.author.get.get.id)
    default(read = everyone, write = owner)
  }

  val tags = rules[Tag] { t =>
    default(read = everyone, write = nobody)
  }
// #rules
