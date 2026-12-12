package guides.desktop

class ShelfSuite extends munit.FunSuite:

  test("the view model needs no toolkit"):
    // #model-test
    val shelf = Shelf(Book("The Hobbit", "J. R. R. Tolkien", 1937), Book("Siddhartha", "Hermann Hesse", 1922))
    shelf.word.set("hesse")
    assertEquals(shelf.found.get.map(_.title.get), Vector("Siddhartha"))
    shelf.found.get.head.read.set(true)
    assertEquals(shelf.unread.get, 1)
    // #model-test
