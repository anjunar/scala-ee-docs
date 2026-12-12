# Data from the server

A list on the server is larger than what a page needs. `RemoteListProperty` holds the part that has been loaded, knows how
long the whole is, and loads more when somebody asks: a button, or a [table](table.md) that is scrolled.

<details><summary>Imports</summary>

```scala src=guides/ui/src/main/scala/guides/ui/demo/Remote.scala#imports
import com.anjunar.scalaee.property.{ListProperty, Property, computed}
import com.anjunar.scalaee.ui.browser.Rendering
import com.anjunar.scalaee.ui.control.data.{RemoteListProperty, RemoteLoader, RemotePage, RemoteSort}
import com.anjunar.scalaee.ui.dsl.DslLayer.render
import com.anjunar.scalaee.ui.html.Button.{button, disabled, disabled_=}
import com.anjunar.scalaee.ui.html.ClassDsl.{classIf, classes, classes_=}
import com.anjunar.scalaee.ui.html.Div.div
import com.anjunar.scalaee.ui.html.ElementComponent
import com.anjunar.scalaee.ui.html.EventDsl.onClick
import com.anjunar.scalaee.ui.html.Li.li
import com.anjunar.scalaee.ui.html.Paragraph.paragraph
import com.anjunar.scalaee.ui.html.TextComponent.text
import com.anjunar.scalaee.ui.html.Ul.ul
import com.anjunar.scalaee.ui.statement.{foreach, when}

import scala.concurrent.{Future, Promise}
import scala.scalajs.js.timers.setTimeout
```

</details>

[▶ Live example](https://docs.anjunar.com/en/guides/ui/remote-data "component: ui/more")

## The loader

A loader turns a query into a page. The query is a type of your own: what your service understands.

```scala src=guides/ui/src/main/scala/guides/ui/demo/Remote.scala#server
/** What a page of books is asked with. */
final case class BookQuery(offset: Int, limit: Int, sort: Vector[RemoteSort] = Vector.empty)

/** Stands for the server: a thousand books, a third of a second away. */
object BookServer:
  private val books = Book.shelf(1000)
  var broken        = false

  def page(query: BookQuery): Future[RemotePage[Book, BookQuery]] =
    val answer = Promise[RemotePage[Book, BookQuery]]()
    setTimeout(350) {
      if broken then answer.failure(IllegalStateException("The server does not answer."))
      else answer.success(read(query))
    }
    answer.future

  def read(query: BookQuery): RemotePage[Book, BookQuery] =
    val items = sorted(query.sort).slice(query.offset, query.offset + query.limit)
    val next  = query.offset + items.size
    RemotePage(
      items,
      offset = Some(query.offset),                         // where these items belong
      nextQuery = Option.when(next < books.size)(query.copy(offset = next)),
      totalCount = Some(books.size)
    )

  private def sorted(by: Vector[RemoteSort]): Vector[Book] =
    by.reverse.foldLeft(books) { (list, sort) =>           // the first key counts most
      val up = sort.field match
        case "title"  => list.sortBy(_.title)
        case "author" => list.sortBy(_.author)
        case "year"   => list.sortBy(_.year)
        case _        => list
      if sort.ascending then up else up.reverse
    }
```

In an application, `page` calls the [server](server-calls.md). Its answer is a `RemotePage`:

| Member | Meaning |
|---|---|
| `items` | the values |
| `offset` | where the first of them stands in the whole list; without it, right after what is loaded |
| `nextQuery` | what asks for the page after this one; `None` at the end |
| `totalCount` | the length of the whole list, when the server knows it |
| `hasMore` | whether there is more, for a server that counts nothing; by default, whether there is a `nextQuery` |

`RemoteLoader.fromPromise` takes a function that answers a JavaScript promise.

## The list

```scala src=guides/ui/src/main/scala/guides/ui/demo/Remote.scala#remote
object Books:
  def list(query: BookQuery): RemoteListProperty[Book, BookQuery] = RemoteListProperty(
    RemoteLoader(BookServer.page),
    query,
    sortUpdater = Some((query, sort) => query.copy(offset = 0, sort = sort.toVector)),
    rangeQueryUpdater = Some((query, from, size) => query.copy(offset = from, limit = size))
  )
```

Two functions say how a query changes. Without them, the list can only go forward, page by page:

* `sortUpdater` builds the query for another order. With it, the headers of a [table](table.md#sorting) sort.
* `rangeQueryUpdater` builds the query for any part of the list. With it, a visitor can jump to row 800 without loading the
  799 before it.

This is the example at the top of the page:

```scala src=guides/ui/src/main/scala/guides/ui/demo/Remote.scala#more
final class LoadMoreDemo extends ElementComponent:
  val tagName = "div"

  private val books = Books.list(BookQuery(0, 4))
  private val shown = Property(Vector.empty[Book])         // what is loaded, for a statement

  override def compose(): Unit =
    render(this) {
      own(books.observeChanges(_ => shown.set(books.get.toVector)))
      ul {
        foreach(shown, _.id)(book => li { text(book.map(b => s"${b.title}, ${b.year}")) {} })
      }
      when(books.errorProperty.map(_.nonEmpty)) {
        paragraph {
          classes = "demo-error"
          text(books.errorProperty.map(_.fold("")(_.getMessage))) {}
        }
      }
      div {
        classes = "demo-actions"
        button(books.loadingProperty.map(if _ then "Loading …" else "More")) {
          disabled = computed(books.loadingProperty() || !books.hasMoreProperty())
          onClick(_ => books.loadMore())
        }
        button("From the start") { onClick(_ => reload(broken = false)) }
        button("Break the server") { onClick(_ => reload(broken = true)) }
      }
      paragraph {
        classes = "demo-result"
        text(computed {
          s"${books.loadedLengthProperty()} of ${books.totalCountProperty().getOrElse("?")}"
        }) {}
      }
      Rendering.afterHydration(reload(broken = false))  // the first page, in the browser
    }

  private def reload(broken: Boolean): Unit =
    BookServer.broken = broken
    books.reload()
```

A [statement](statements.md) needs a holder of values. `observeChanges` reports every change of what is loaded, and `get`
answers it. With a table, a grid or a list, you pass the `RemoteListProperty` itself and need neither.

| Member | What it does |
|---|---|
| `loadMore()` | the next page |
| `reload()`, `reload(query)` | starts again, from the first query or another one |
| `ensureRangeLoaded(from, until)` | what is missing in this part |
| `applySorting(sorts)` | starts again in another order |
| `loadingProperty` | whether a request is on its way |
| `errorProperty` | what the last one failed with, until the next one starts |
| `hasMoreProperty`, `totalCountProperty`, `loadedLengthProperty` | what the buttons and the counter show |
| `add`, `update`, `removeAt`, `clear` | changes what is loaded, after the server has agreed to a change |

When a request fails, what is loaded stays. `loadMore()` and `reload()` answer a `Future`, so a handler can also wait for the
result itself.

If a `reload` overtakes a request that is still on its way, the old answer is dropped: the visitor never sees the results of
the search before. Asking twice for the same thing sends one request.

## A search

A search is a `reload` with another query. Wait until the visitor pauses:

```scala src=guides/ui/src/main/scala/guides/ui/Pieces.scala#search
final case class Search(word: String, offset: Int = 0)

def searchFor(words: ReadOnlyProperty[String], results: RemoteListProperty[String, Search])(using
    component: AbstractComponent
): Unit =
  var waiting = Subscription.empty
  component.own(words.onChange { (_, word) =>
    waiting.close()                                                   // the visitor types on
    waiting = UiThread.schedule(250.millis)(results.reload(Search(word)))
  })
```

## With the page from the server

When the [server renders](rendering.md) the page, the first rows should be in it. The route loads the first page before the
component is made, and the list starts with it:

```scala src=guides/ui/src/main/scala/guides/ui/demo/Remote.scala#first
/** A list that has its first page already, such as one the server rendered the page with. */
def startingWith(query: BookQuery, first: RemotePage[Book, BookQuery]) =
  val books = RemoteListProperty(
    RemoteLoader(BookServer.page),
    query,
    initialItems = first.items,
    sortUpdater = Some((query, sort) => query.copy(offset = 0, sort = sort.toVector)),
    rangeQueryUpdater = Some((query, from, size) => query.copy(offset = from, limit = size))
  )
  books.totalCountProperty.set(first.totalCount)
  books.nextQueryProperty.set(first.nextQuery)
  books.hasMoreProperty.set(first.nextQuery.nonEmpty)
  books
```

Server and browser then draw the same rows, and the browser goes on from there. A `DataGrid` needs this: over a remote list
that is still empty, it begins to load while the browser takes over the server's HTML, and the two no longer match.

## A source of your own

Tables, grids and lists take a `ListDataSource`: a length, a value at a position that may be missing, and changes to observe.
A `ListProperty` becomes one by itself. `RemoteListDataSource` adds the loading, for a source that keeps its pages elsewhere.

<!-- pages: written by docsSync -->

---

[← Carousel](carousel.md) · [Contents](../../SUMMARY.md) · [Table →](table.md)
