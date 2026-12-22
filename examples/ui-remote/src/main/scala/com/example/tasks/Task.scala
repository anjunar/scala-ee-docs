package com.example.tasks

import com.anjunar.scalaee.orm.{Root, SchemaId, Table}
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.validation.constraints.{NotBlank, Size}

/** Something to do: a row of the table `task` and the model the pages' forms bind to. It has an id and a version from
  * `Root`; the forms check its constraints, on the server.
  *
  * `@SchemaId` is a member's name for the database that never changes: a member that is renamed keeps its data.
  */
@Table("task")
@SchemaId("5b1f0a01")
class Task extends Root:

  @NotBlank
  @Size(max = 80)
  @SchemaId("5b1f0a02")
  val title = Property("")

  @Size(max = 500)
  @SchemaId("5b1f0a03")
  val note = Property("")

  @SchemaId("5b1f0a04")
  val done = Property(false)
