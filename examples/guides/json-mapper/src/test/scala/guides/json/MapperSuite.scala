package guides.json

import java.time.LocalDate

// #test-imports
import com.anjunar.scalaee.json.Json
import com.anjunar.scalaee.json.mapper.*
import com.anjunar.scalaee.json.mapper.spi.AccessControl
import com.anjunar.scalaee.property.path.each
// #test-imports
import com.anjunar.scalaee.json.mapper.time.*

class MapperSuite extends munit.FunSuite:

  // #mapper
  val mapper = JsonMapper.builder
    .access(AccessControl.permitAll) // a client's choice; a server names its policy (see below)
    .javaTime()                      // the codecs of java.time, from -time
    .build()
  // #mapper

  private def obj(j: Json): Json.Obj = j.asInstanceOf[Json.Obj]

  test("writing, with a view"):
    val c = Customer()
    c.name.set("Ada"); c.email.set("ada@example.org"); c.home.get.city.set("Berlin")
    // #write
    mapper.write(c).render                                       // everything bound, the computed label too
    mapper.write(c, View[Customer](_.name, _.home.get.city)).render
    // {"id":"…","name":"Ada","home":{"city":"Berlin"}}
    // #write
    val all = obj(mapper.write(c))
    assert(all.contains("label"), all.render)
    assertEquals(
      mapper.write(c, View[Customer](_.name, _.home.get.city)).render,
      s"""{"id":"${c.id.get}","name":"Ada","home":{"city":"Berlin"}}"""
    )

  test("mounted, named and default views"):
    // #views
    object Views:
      val summary = View[User](_.nickName)
      val list    = View[Post](_.title).mount(_.author, summary).mount(_.tags.each, View[Tag](_.label))
      val full    = list ++ View[Post](_.text)

    val blog = JsonMapper.builder
      .access(AccessControl.permitAll)
      .view("Post.full", Views.full) // a name for what names a view at run time
      .defaultView(Views.list)       // for the calls that name none
      .build()
    // #views
    assertEquals(Views.list, View[Post](_.title, _.author.get.get.nickName, _.tags.each.label))
    val ann  = User(); ann.nickName.set("ann"); ann.email.set("ann@example.com")
    val post = Post(); post.author.set(Some(ann)); post.title.set("Spring"); post.text.set("Long text")
    // #views-use
    blog.write(post).render
    // {"id":"…","author":{"id":"…","nickName":"ann"},"title":"Spring","tags":[]}
    blog.write(post, blog.view[Post]("Post.full")) // the text too
    // #views-use
    assertEquals(
      blog.write(post).render,
      s"""{"id":"${post.id.get}","author":{"id":"${ann.id.get}","nickName":"ann"},"title":"Spring","tags":[]}"""
    )
    assert(obj(blog.write(post, blog.view[Post]("Post.full"))).contains("text"))

  test("reading a new object"):
    // #read
    val person = mapper.read[Person](Json.parse("""{"name":"Grace","born":"1906-12-09","e_mail":"grace@example.org"}"""))
    (person.name, person.born, person.email) // ("Grace", Some(1906-12-09), Some("grace@example.org"))
    // #read
    assertEquals((person.name, person.born, person.email), ("Grace", Some(LocalDate.of(1906, 12, 9)), Some("grace@example.org")))
    assertEquals(person.secret, "")
    assert(!obj(mapper.write(person)).contains("secret"))

  test("merging in two phases"):
    val c = Customer(); c.name.set("Ada")
    // #merge
    val change = mapper.prepare(Json.parse("""{"name":"Ada L.","tags":["vip"]}"""), c)
    change.ok                      // true: no problems
    change.changes.map(_.pathText) // Vector("/name", "/tags")
    c.name.get                     // "Ada": nothing is written before apply
    change.apply()                 // now c is changed, each property notified once
    // #merge
    assert(change.ok)
    assertEquals(change.changes.map(_.pathText), Vector("/name", "/tags"))
    assertEquals((c.name.get, c.tags.snapshot), ("Ada L.", Seq("vip")))
    // #merge-same
    mapper.prepare(mapper.write(c), c).isEmpty // true: what was just written changes nothing
    // #merge-same
    assert(mapper.prepare(mapper.write(c), c).isEmpty)

  test("problems and input rules"):
    val c = Customer()
    // #problems
    val wrong = mapper.prepare(Json.parse("""{"name":7,"nope":1}"""), c)
    wrong.problems.all.map(p => p.pathText -> p.code) // Vector("/name" -> "type-mismatch")
    wrong.notes.map(n => n.pathText -> n.code)        // Vector("/nope" -> "unknown-property"): ignored, noted
    wrong.problems.toJson                              // the answer a REST resource sends
    // #problems
    assertEquals(wrong.problems.all.map(p => p.pathText -> p.code), Vector("/name" -> "type-mismatch"))
    assertEquals(wrong.notes.map(n => n.pathText -> n.code), Vector("/nope" -> "unknown-property"))
    intercept[JsonMappingException](wrong.orThrow())
    // #strict
    val strict = mapper.prepare(Json.parse("""{"nope":1}"""), c, View.all[Customer], MergeOptions().withRules(InputRules.strict))
    strict.problems.all.map(_.code) // Vector("unknown-property"): every refusal a problem
    // #strict
    assertEquals(strict.problems.all.map(_.code), Vector("unknown-property"))
    // #messages
    val german = JsonMapper.builder.access(AccessControl.permitAll).messages(ProblemMessages.german).build()
    german.prepare(Json.parse("""{"name":7}"""), c).problems.all.head.message // "Erwartet: eine Zeichenkette, gefunden: 7"
    wrong.problems.all.head.parameters // Map("expected" -> "string", "found" -> "number", "value" -> "7")
    // #messages
    assertEquals(german.prepare(Json.parse("""{"name":7}"""), c).problems.all.head.message, "Erwartet: eine Zeichenkette, gefunden: 7")
    assertEquals(wrong.problems.all.head.parameters, Map[String, Any]("expected" -> "string", "found" -> "number", "value" -> "7"))

  test("a library class configured on the builder"):
    // #bind
    val links = JsonMapper.builder
      .access(AccessControl.permitAll)
      .bind[Link](_.name(_.href, "url").ignore(_.cacheKey))
      .build()
    links.write(Link("self", "/posts/1", "a1b2")).render // {"rel":"self","url":"/posts/1"}
    // #bind
    assertEquals(links.write(Link("self", "/posts/1", "a1b2")).render, """{"rel":"self","url":"/posts/1"}""")

  test("a patch"):
    val c = Customer()
    // #patch
    val patch = mapper.patch[Customer](Json.parse("""{"email":"ada@example.com"}""")) // checked now, applied later
    mapper.prepare(patch, c).orThrow().apply()
    // #patch
    assertEquals(c.email.get, "ada@example.com")

  test("change tracking"):
    val c = Customer(); c.name.set("Ada")
    // #track
    val tracked = mapper.track(c, View.all[Customer], always = View[Customer](_.version))
    c.name.set("Ada L.")
    tracked.changes.render // {"id":"…","name":"Ada L.","version":0}: the identity, `always`, what differs
    c.name.set("Ada")
    tracked.isChanged      // false: written back is no change
    // #track
    assertEquals(obj(tracked.changes).fields.map(_._1), Vector("id", "version"))
    c.name.set("Ada L.")
    assertEquals(obj(tracked.changes).fields.map(_._1), Vector("id", "name", "version"))
    val server = mapper.read[Customer](tracked.baseline, View.all[Customer])
    // #track-send
    mapper.merge(tracked.changes, server, View.all[Customer]) // on the server: read as the whole document would be
    tracked.reset()                                           // the answer merged: the new baseline
    // #track-send
    assertEquals(server.name.get, "Ada L.")
    assert(!tracked.isChanged)

  test("the access field"):
    val c = Customer(); c.name.set("Ada")
    // #access-field
    mapper.write(c, View[Customer](_.name, _.label), WriteOptions().withAccess(true)).render
    // {"id":"…","name":"Ada","label":"Ada <>","$access":["name"]}
    // #access-field
    assertEquals(obj(mapper.write(c, View[Customer](_.name, _.label), WriteOptions().withAccess(true)))("$access").render, """["name"]""")

  test("schemas"):
    // #schema
    mapper.schema[Person](View.all[Person], SchemaFor.Create) // JSON Schema of what a create accepts
    // #schema
    val s = obj(mapper.schema[Person](View.all[Person], SchemaFor.Create))
    assert(obj(s("properties")).contains("e_mail"), s.render)
