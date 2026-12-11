package guides.reflection

// #imports
import com.anjunar.scalaee.reflection.*
// #imports

class ReflectionSuite extends munit.FunSuite:

  test("a class read through its descriptor"):
    // #read
    val greeting: ClassDescriptor[Greeting] = Reflection.of[Greeting]

    val hello = greeting.constructors.head.newInstance("en", "Hello")
    val text  = greeting.property("text").flatMap(_.typed[String]).get // Property[Greeting, String]
    text.set(hello, "Hi")

    val greet = greeting.methodsNamed("greet").head
    greet.invoke(hello, "world", "!") // "Hi, world!"
    // #read
    assertEquals(text.get(hello), "Hi")
    assertEquals(greet.invoke(hello, "world", "!"), "Hi, world!")
    assertEquals(hello.text, "Hi")

  test("the order of properties"):
    // #order-result
    Reflection.of[Article].declared.properties.map(_.name) // title, body, label
    Reflection.of[Article].properties.map(_.name)          // title, body, label, created, id, createdBy
    // #order-result
    assertEquals(Reflection.of[Article].declared.properties.map(_.name), Seq("title", "body", "label"))
    assertEquals(
      Reflection.of[Article].properties.map(_.name),
      Seq("title", "body", "label", "created", "id", "createdBy")
    )

  test("arguments by name, defaults left out"):
    val greeting = Reflection.of[Greeting]
    val hello    = new Greeting("en", "Hello")
    // #named
    val greet = greeting.methodsNamed("greet").head
    greet.invokeWith(hello, Arguments.named("name" -> "Ann")) // "Hello, Ann!": punctuation keeps its default
    // #named
    assertEquals(greet.invokeWith(hello, Arguments.named("name" -> "Ann")), "Hello, Ann!")
    assertEquals(greet.invokeWith(hello, Arguments.named("punctuation" -> "?", "name" -> "Bo")), "Hello, Bo?")

  test("annotations as typed instances"):
    // #annotations
    Reflection.of[User].annotation[Table].map(_.name) // Some("users")
    Reflection.registry.annotatedWith[Table].map(_.name) // the classes that carry @Table: Role, User
    // #annotations
    assertEquals(Reflection.of[User].annotation[Table].map(_.name), Some("users"))
    assertEquals(Reflection.of[Role].annotation[Table].map(_.name), Some(""))
    assertEquals(Reflection.registry.annotatedWith[Table].map(_.name).toSet, Set("User", "Role"))

  test("a copy of a case class with one property changed"):
    // #updated
    val home   = Address("Main Street 1", "Berlin")
    val city   = Reflection.of[Address].property("city").flatMap(_.typed[String]).get
    val moved  = city.updated(home, "Hamburg") // Address("Main Street 1", "Hamburg")
    // #updated
    assertEquals(moved, Address("Main Street 1", "Hamburg"))
    assertEquals(home.city, "Berlin")

  test("private members through PrivateAccess"):
    // #private-read
    val counter = new Counter
    counter.increment()
    val count = Reflection.of[Counter].property("count").flatMap(_.typed[Int]).get
    count.get(counter) // 1
    // #private-read
    assertEquals(count.get(counter), 1)
    assertEquals(count.visibility, Visibility.Private)

  test("types and conformance"):
    // #types
    given TypeLookup = Reflection.registry // where conformance finds the classes' parents

    val strings = Reflection.typeOf[List[String]]
    val things  = Reflection.typeOf[Seq[Any]]
    strings.show                    // "List[String]"
    strings.conformsTo(things)      // Conformance.Yes
    things.conformsTo(strings)      // Conformance.No
    // #types
    assertEquals(strings.conformsTo(things), Conformance.Yes)
    assertEquals(things.conformsTo(strings), Conformance.No)
