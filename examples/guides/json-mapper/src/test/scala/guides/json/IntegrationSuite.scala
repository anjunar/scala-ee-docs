package guides.json

import com.anjunar.scalaee.json.Json
import com.anjunar.scalaee.json.mapper.*
import com.anjunar.scalaee.json.mapper.spi.AccessControl
import com.anjunar.scalaee.property.policy.Policy
import com.anjunar.scalaee.property.resolution.PropertyResolver
import com.anjunar.scalaee.reflection.Reflection

// #validation-imports
import com.anjunar.scalaee.json.mapper.validation.* // validation(factory), forMapper
import com.anjunar.scalaee.validation.ValidatorFactory
// #validation-imports
// #policy-imports
import com.anjunar.scalaee.json.mapper.policy.PolicyAccess
// #policy-imports

class IntegrationSuite extends munit.FunSuite:

  test("validation of every object a document writes"):
    // #validation
    val builder = JsonMapper.builder.access(AccessControl.permitAll)
    val factory = ValidatorFactory.builder.forMapper(builder).build() // JSON names in paths, holders as values
    val mapper  = builder.validation(factory).build()

    val ada    = Customer(); ada.name.set("Ada")
    val change = mapper.prepare(Json.parse("""{"name":"","email":"ann@"}"""), ada)
    change.problems.all.map(p => p.pathText -> p.code)
    // Vector("/name" -> "constraint", "/email" -> "constraint")
    // #validation
    assertEquals(change.problems.all.map(p => p.pathText -> p.code), Vector("/name" -> "constraint", "/email" -> "constraint"))
    // #validation-new
    mapper.prepareNew[Customer](Json.parse("""{"email":"ann@example.com"}""")).problems.all.map(_.pathText)
    // Vector("/name"): a new object is checked whole
    // #validation-new
    assertEquals(mapper.prepareNew[Customer](Json.parse("""{"email":"ann@example.com"}""")).problems.all.map(_.pathText), Vector("/name"))

  test("the policy decides what a caller sees and changes"):
    // #policy
    val properties = PropertyResolver() // one resolver for the mapper and the policy
    val policy     = Policy.build(properties, Access)(Rules.users, Rules.posts, Rules.tags)
    val mapper     = JsonMapper.builder.access(AccessControl.permitAll).properties(properties).build()
    mapper.preload(Reflection.of[User], Reflection.of[Post], Reflection.of[Tag])
    PolicyAccess.check(policy, mapper) // at startup: the same resolver, every bound class covered

    def as(caller: Caller): JsonMapper = mapper.withAccess(PolicyAccess(policy.session(caller), mapper))
    // #policy
    val ann = User(); ann.nickName.set("ann"); ann.email.set("ann@example.com"); ann.password.set("secret")
    val bob = User()
    // #policy-use
    as(Caller(Some(bob.id.get))).write(ann).render // {"id":"…","nickName":"ann"}
    as(Caller(Some(ann.id.get))).write(ann).render // {"id":"…","nickName":"ann","email":"ann@example.com"}

    val change = as(Caller(Some(bob.id.get))).prepare(Json.parse("""{"nickName":"bob was here"}"""), ann)
    change.notes.map(n => n.pathText -> n.code) // Vector("/nickName" -> "denied"): ignored, noted
    // #policy-use
    assertEquals(as(Caller(Some(bob.id.get))).write(ann).render, s"""{"id":"${ann.id.get}","nickName":"ann"}""")
    assertEquals(
      as(Caller(Some(ann.id.get))).write(ann).render,
      s"""{"id":"${ann.id.get}","nickName":"ann","email":"ann@example.com"}"""
    )
    assertEquals(change.notes.map(n => n.pathText -> n.code), Vector("/nickName" -> "denied"))
    assert(change.isEmpty)
