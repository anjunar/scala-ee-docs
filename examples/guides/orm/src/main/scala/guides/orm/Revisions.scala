package guides.orm

import com.anjunar.scalaee.orm.*
import com.anjunar.scalaee.property.Property

// Two releases of one table, for the DDL manager's recipe. An application has one class per table; the guide keeps
// both so that one test can run the migration between them.

// #revision-1
@Table("member") @SchemaId("member")
final class MemberV1 extends Root:
  @SchemaId("member.name") val name = Property("")
  val note                          = Property(Option.empty[String])
// #revision-1

// #revision-2
@Table("member") @SchemaId("member")
final class MemberV2 extends Root:
  @SchemaId("member.name") val fullName = Property("") // renamed: the stable id says it is the same column
  val nickname                          = Property("") // new, and NOT NULL: the rows need a value
  // note is gone: dropping it needs an approval
// #revision-2
