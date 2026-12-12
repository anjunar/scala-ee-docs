package guides.desktop

import com.anjunar.scalaee.property.{ListProperty, Property, ReadOnlyProperty, computed}

// #model
final class Book(name: String, writer: String, val year: Int):
  val title  = Property(name)
  val author = Property(writer)
  val read   = Property(false)

/** What both views show: no type of JavaFX and none of the browser. */
final class Shelf(books: Book*):
  val all    = ListProperty[Book](books*)
  val word   = Property("")
  val chosen = Property(Option.empty[Book])

  val found: ReadOnlyProperty[Vector[Book]] = computed {
    val sought = word().trim.toLowerCase
    def words(book: Book) = s"${book.title()} ${book.author()}".toLowerCase
    all().snapshot.filter(book => words(book).contains(sought))
  }
  val unread: ReadOnlyProperty[Int] = computed(all().snapshot.count(book => !book.read()))

  def add(title: String): Unit =
    if title.trim.nonEmpty then all.add(Book(title.trim, "unknown", 2026))

  def removeChosen(): Unit =
    chosen.get.foreach(all.remove)
    chosen.set(None)
// #model
