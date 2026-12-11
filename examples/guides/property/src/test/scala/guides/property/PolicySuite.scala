package guides.property

import java.util.UUID

import com.anjunar.scalaee.property.path.PropertyPath
import com.anjunar.scalaee.property.policy.*
import com.anjunar.scalaee.property.resolution.PropertyResolver

// #vocabulary
/** Who is asking: the application's own type. */
final case class Caller(user: Option[UUID], roles: Set[String])

/** The application's vocabulary: its caller type, its principal type, and its rules. */
object Access extends PolicyDsl[Caller, UUID]:
  def principal(caller: Caller): Option[UUID] = caller.user // None: an anonymous caller

  val administrator = caller("administrator")(_.roles("Administrator"))
// #vocabulary

// #sections
import Access.*

object Rules:
  val users = rules[User] { u =>
    ownedBy(u.id)
    readable(u.id)
    readable(u.nickName); writable(u.nickName, owner)
    readable(u.email, owner || administrator); writable(u.email, owner)
    hidden(u.password)
  }

  val posts = rules[Post] { p =>
    ownedBy(p.author.get.get.id)            // the author's id: the holder's value, the Option's value, its id
    default(read = everyone, write = owner) // every member Post declares and names nowhere else
  }
// #sections

class PolicySuite extends munit.FunSuite:

  // #build
  val policy: Policy[Caller, UUID] = Policy.build(PropertyResolver(), Access)(Rules.users, Rules.posts)
  // #build

  test("who may read and write what"):
    val ann = new User
    val bob = new User
    ann.email.set("ann@example.com")
    // #decide
    val asAnn   = policy.session(Caller(Some(ann.id.get), Set.empty))
    val asBob   = policy.session(Caller(Some(bob.id.get), Set.empty))
    val asAdmin = policy.session(Caller(Some(UUID.randomUUID()), Set("Administrator")))
    val email   = PropertyPath[User](_.email)

    asAnn.on(ann).mayRead(email)   // true: the owner
    asBob.on(ann).mayRead(email)   // false
    asAdmin.on(ann).mayRead(email) // true: an administrator
    asAdmin.on(ann).mayWrite(email) // false: only the owner writes it
    // #decide
    assert(asAnn.on(ann).mayRead(email))
    assert(!asBob.on(ann).mayRead(email))
    assert(asAdmin.on(ann).mayRead(email))
    assert(!asAdmin.on(ann).mayWrite(email))
    assert(!asAnn.on(ann).mayRead(PropertyPath[User](_.password)))

    val post = new Post
    post.author.set(Some(ann))
    assert(asBob.on(post).mayRead(PropertyPath[Post](_.title)))
    assert(!asBob.on(post).mayWrite(PropertyPath[Post](_.title)))
    assert(asAnn.on(post).mayWrite(PropertyPath[Post](_.title)))

  test("a property without a decision fails the build"):
    // #closed
    val forgotten = rules[User] { u =>
      ownedBy(u.id)
      readable(u.id); readable(u.nickName); readable(u.email)
    } // the password is decided by nothing
    val failure = intercept[PolicyException](Policy.build(PropertyResolver(), Access)(forgotten))
    val problems = failure.problems // one line per problem: the type, the property and what is missing
    // #closed
    assert(problems.exists(_.contains("password")), problems.mkString("\n"))

  test("the policy described"):
    // #describe
    policy.describe // one line per class and property: a golden file for reviews
    // #describe
    assert(policy.describe.contains("email"), policy.describe)

// #managed
object Shared:
  val phone = Managed("phone") // not public: by default only the owner reads it

  val profiles = rules[Profile] { p =>
    ownedBy(p.id)
    readable(p.id)
    readable(p.phone, managed(phone)); writable(p.phone, owner)
  }
// #managed

class SharingSuite extends munit.FunSuite:

  test("the owner chooses who reads a field"):
    val ann = new Profile
    val bob = UUID.randomUUID()
    val cy  = UUID.randomUUID()
    // #prepare
    val policy = Policy.build(PropertyResolver(), Access)(Shared.profiles)

    // The store of the owners' choices: Ann shares her phone number with Bob.
    val stored = Map(SharingKey(ann.id.get, "phone") -> Sharing(everyone = false, principals = Set(bob)))
    val store: FactLoader[SharingKey[UUID], Sharing[UUID]] = questions => stored.filter((key, _) => questions(key))

    val asBob = policy.session(Caller(Some(bob), Set.empty)).using(Access.sharing, store)
    asBob.prepare(ann)                                      // loads what the decisions on ann will read
    asBob.on(ann).mayRead(PropertyPath[Profile](_.phone)) // true
    // #prepare
    assert(asBob.on(ann).mayRead(PropertyPath[Profile](_.phone)))
    val asCy = policy.session(Caller(Some(cy), Set.empty)).using(Access.sharing, store)
    asCy.prepare(ann)
    assert(!asCy.on(ann).mayRead(PropertyPath[Profile](_.phone)))
    val unprepared = policy.session(Caller(Some(cy), Set.empty)).using(Access.sharing, store)
    intercept[FactNotLoaded](unprepared.on(ann).mayRead(PropertyPath[Profile](_.phone)))
