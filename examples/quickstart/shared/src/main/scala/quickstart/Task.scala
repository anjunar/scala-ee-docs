package quickstart

import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.validation.constraints.{NotBlank, Size}

// #task
/** Something to do. Its state lives in properties, which a form binds to and the JSON mapper reads and writes. */
@reflect
class Task:

  @NotBlank
  @Size(max = 80)
  val title = Property("")

  val done = Property(false)
// #task
