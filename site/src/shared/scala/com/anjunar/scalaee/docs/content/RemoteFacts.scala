package com.anjunar.scalaee.docs.content

/** What the home page's piece on Scala EE Remote quotes from the guide `guides/ui/remote.md`; `NavigationSuite` compares. */
object RemoteFacts {

  /** The lines of `examples/ui-remote`, TaskList.scala, as the guide's snippets have them. */
  val Code: Vector[String] = Vector(
    "on(\"submit\", EventRule.prevent) { _ =>",                                                  // 0
    "  if fresh.validate() then",                                                                // 1
    "    Remote.later:",                                                                         // 2
    "      tasks.add(fresh.value.get)",                                                          // 3
    "      fresh.setModel(new Task)",                                                            // 4
    "      fresh.resetInteractionState()",                                                       // 5
    "}",                                                                                         // 6
    "on(\"change\") { _ => Remote.later(tasks.tick(task.get.id.get, done.value.get)) }",         // 7
    "own(tasks.onChange(() => Remote.later(shown.set(tasks.all))(using this)))"                  // 8
  )

  /** From "What it is for" and "Settings and cost". */
  val Facts: Vector[(String, String)] = Vector(
    "33 KB"  -> "is the browser's whole program, ready-made",
    "156 KB" -> "of the server's memory for an open page",
    "0.3 ms" -> "until half of the answers are ready, with 5,000 users at work"
  )
}
