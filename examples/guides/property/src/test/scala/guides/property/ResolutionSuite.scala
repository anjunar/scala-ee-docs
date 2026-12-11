package guides.property

// #imports
import com.anjunar.scalaee.property.path.*
import com.anjunar.scalaee.property.resolution.*
// #imports

class ResolutionSuite extends munit.FunSuite:

  test("the logical properties of a model"):
    val customer = new Customer
    // #resolve
    val resolver = PropertyResolver() // shared between threads; it caches the models
    val model    = resolver.resolve[Customer]
    model.property("name") match
      case Some(name: LogicalProperty.Scalar[Customer]) if name.isWritable => name.set(customer, "Ann")
      case _                                                               => ()
    // #resolve
    assertEquals(customer.name.get, "Ann")
    assert(model.property("label").exists(p => p.isInstanceOf[LogicalProperty.Plain[?]] && !p.isWritable))
    assert(model.property("addresses").exists(_.isInstanceOf[LogicalProperty.ListOf[?]]))

  test("paths through a model"):
    val resolver = PropertyResolver()
    // #path
    val city = PropertyPath[Customer](_.addresses.each.city) // a PropertyPath[Customer, String]
    city.render                                              // "Customer.addresses[*].city"
    city == PropertyPath[Customer](_.addresses.each.city)    // true: the same path, written elsewhere
    resolver.resolve(city).valueType.show                    // "String"
    // #path
    assertEquals(city.render, "Customer.addresses[*].city")
    assertEquals(city, PropertyPath[Customer](_.addresses.each.city))
    assertEquals(resolver.resolve(city).valueType.show, "String")
