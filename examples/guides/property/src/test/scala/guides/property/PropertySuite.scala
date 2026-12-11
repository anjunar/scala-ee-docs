package guides.property

import scala.collection.mutable.ArrayBuffer

// #imports
import com.anjunar.scalaee.property.*
// #imports

class PropertySuite extends munit.FunSuite:

  test("a property notifies on change, not on an equal write"):
    val seen = ArrayBuffer.empty[String]
    def println(line: String): Unit = seen += line
    // #scalar
    val name = Property("Ann")
    val sub  = name.onChange((before, after) => println(s"$before -> $after"))
    name.set("Bob")            // prints "Ann -> Bob"
    name.set("Bob")            // equal: prints nothing
    name.modify(_.toUpperCase) // prints "Bob -> BOB"
    sub.close()                // the listener is never called again
    // #scalar
    name.set("Cy")
    assertEquals(seen.toList, List("Ann -> Bob", "Bob -> BOB"))

  test("observe, and a group of subscriptions"):
    val name  = Property("Ann")
    val age   = Property(30)
    val shown = ArrayBuffer.empty[String]
    var checks = 0
    def render(value: String): Unit = shown += value
    def validate(): Unit            = checks += 1
    // #subscriptions
    val subscriptions = Subscriptions()
    subscriptions += name.observe(value => render(value)) // at once with "Ann", then with each new value
    subscriptions += age.onChange((_, _) => validate())
    // later, when the owner goes away:
    subscriptions.close()
    // #subscriptions
    name.set("Bo")
    assertEquals(shown.toList, List("Ann"))
    assertEquals(checks, 0)

  test("derived values and batches"):
    val seen = ArrayBuffer.empty[String]
    def println(line: String): Unit = seen += line
    // #computed
    val first = Property("Ann")
    val last  = Property("Lee")
    val full  = computed { s"${first()} ${last()}" } // first() reads and records a dependency
    full.get                                         // "Ann Lee"
    full.onChange((_, now) => println(now))
    first.set("Bo")                                  // prints "Bo Lee"
    // #computed
    // #batch
    Property.batch {
      first.set("Cy")
      last.set("Moe")
    } // full's listener runs once, with "Cy Moe"
    // #batch
    assertEquals(seen.toList, List("Bo Lee", "Cy Moe"))

  test("bindings"):
    // #bind
    val source = Property(1)
    val target = Property(0)
    val link   = target.bind(source) // target follows source; target.set(…) throws BoundPropertyException
    source.set(2)                    // target.get == 2
    link.close()                     // target keeps 2 and is writable again
    // #bind
    assertEquals(target.get, 2)
    // #bind-both
    val cents = Property(150L)
    val text  = Property("")
    text.bindBidirectional(cents, (t: String) => t.toLong, (c: Long) => c.toString)
    text.get       // "150": the receiver adopts the other side's value first
    text.set("99") // cents.get == 99
    // #bind-both
    assertEquals(cents.get, 99L)

  test("collections report what changed"):
    val steps = ArrayBuffer.empty[ListStep[String]]
    // #list
    val lines = ListProperty("a", "b", "c")
    lines.onChange(change => steps ++= change.steps)
    lines.add("d")    // Inserted(3, [d])
    lines(1) = "B"    // Replaced(1, [b], [B])
    lines.removeAt(0) // Removed(0, [a])
    lines.move(0, 2)  // Moved(0, 2)
    // #list
    assertEquals(
      steps.toList,
      List(
        ListStep.Inserted(3, Vector("d")),
        ListStep.Replaced(1, Vector("b"), Vector("B")),
        ListStep.Removed(0, Vector("a")),
        ListStep.Moved(0, 2)
      )
    )
    val diff = ArrayBuffer.empty[ListStep[Int]]
    // #set-all
    val ids = ListProperty(1, 2, 3, 4)
    ids.onChange(change => diff ++= change.steps)
    ids.setAll(Seq(1, 3, 4, 5)) // Removed(1, [2]), Inserted(3, [5]): the elements that stay are not touched
    // #set-all
    assertEquals(diff.toList, List(ListStep.Removed(1, Vector(2)), ListStep.Inserted(3, Vector(5))))
    // #set-map
    val tags   = SetProperty("new")
    val scores = MapProperty("math" -> 90)
    tags.add("new")     // already there: no change
    scores("math") = 95 // Replaced(math, 90, 95)
    scores("art") = 70  // Added(art, 70)
    scores.asMap        // a live, read-only scala.collection.Map
    // #set-map
    assertEquals(scores.snapshot, Map("math" -> 95, "art" -> 70))
    assertEquals(tags.asSet.toSet, Set("new"))

  test("a component's own write, skipped for its own listener"):
    var external = 0
    // #skip-pending
    val errors = ListProperty[String]()
    val sub    = errors.onChange(_ => external += 1) // counts the writes others make

    def render(messages: Seq[String]): Unit =
      Property.batch {
        errors.setAll(messages)
        sub.skipPending() // this listener never sees the component's own write
      }
    // #skip-pending
    render(Seq("required"))
    assertEquals(external, 0)
    errors.add("from the server")
    assertEquals(external, 1)

  test("a collection that loads when it is first used"):
    val database = Map(7L -> Seq("tea", "milk"))
    var loads    = 0
    def linesOf(orderId: Long): Seq[String] =
      loads += 1
      database(orderId)
    // #unload
    val lines = ListProperty[String]()
    lines.unload(() => lines.fill(linesOf(7L)))
    lines.isLoaded // false: isLoaded, toString and adding a listener do not load
    lines.size     // calls the loader once, then answers 2
    // #unload
    assertEquals(lines.size, 2)
    assertEquals(loads, 1)
    assert(lines.isLoaded)

  test("the owner's pointer, kept inside the operation"):
    // #containment-use
    val order = new Order
    val line  = new Line("tea")
    order.lines.add(line)        // line.order is Some(order) when add returns
    Property.batch {
      order.lines.remove(line)   // line.order is None at once; listeners run when the batch ends
    }
    // #containment-use
    assertEquals(line.order.get, None)
    order.lines.add(line)
    assertEquals(line.order.get, Some(order))
