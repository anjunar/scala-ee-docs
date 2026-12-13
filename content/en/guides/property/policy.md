# The Property Policy

Declare field-level read and write authorization once per domain type, compile and verify completeness at startup, and
enforce the exact same rules in two places: JSON Mapper strips or rejects unauthorized fields on serialization and
merge, while ORM translates the same policy directly into SQL `WHERE` predicates.

## What it is for

Authorization logic leaks whenever each REST endpoint manually decides whether a caller may see a user's email address —
sooner or later, a nested author summary or search endpoint forgets the check. The Property Policy defines visibility
once alongside the model. JSON Mapper automatically omits unreadable properties and denies unauthorized writes, while
ORM queries apply the identical rule so filtering by email never reveals rows whose email the caller cannot read.

Policies are **closed by default**: leave a single property uncovered and `Policy.build` fails at startup with an exact
diagnostic telling you which rule is missing.

Jakarta EE offers only method-level `@RolesAllowed`; field-level visibility typically falls back to ad-hoc `@JsonView`
hierarchies and per-role DTOs.

## The build

The policy is the artifact `scala-ee-property-policy` of [Property](index.md), on the JVM and Scala.js; its build is
the one of [the Property guide](index.md#the-build). The JSON mapper's bridge is `scala-ee-json-mapper-policy`, the
ORM's adapter `scala-ee-orm-policy`, and `scala-ee-property-policy-cdi` gives a CDI application the caller of the
request and the session as beans.

## A vocabulary

A vocabulary names the type of the caller, the type of a principal (the identity an owner is compared with), and the
application's own rules:

```scala src=guides/property/src/test/scala/guides/property/PolicySuite.scala#vocabulary
/** Who is asking: the application's own type. */
final case class Caller(user: Option[UUID], roles: Set[String])

/** The application's vocabulary: its caller type, its principal type, and its rules. */
object Access extends PolicyDsl[Caller, UUID]:
  def principal(caller: Caller): Option[UUID] = caller.user // None: an anonymous caller

  val administrator = caller("administrator")(_.roles("Administrator"))
```

Every vocabulary has these rules, which combine with `&&`, `||` and `!`:

| Rule | Allows |
|---|---|
| `everyone`, `nobody` | always, never |
| `owner` | the caller's principal is the object's owner |
| `whileNew` | the object is being created by this call |
| `caller(name)(test)` | a test of the caller alone, evaluated once per session |
| `test[E](name)(test)` | a test of the caller and the object |
| `managed(setting)` | the owner's own choice, stored: visible to everyone, to some, or to nobody |
| `asks(fact)(question)(decide)` | a fact of the application's own, loaded before the decisions |

## Sections

A section holds the rules of one type. Its lambda's parameter is no object: the compiler captures the paths written on
it, so that a renamed property is a compile error, not a silent hole.

```scala src=guides/property/src/main/scala/guides/property/Model.scala#policy-model
final class User:
  val id       = Property(UUID.randomUUID())
  val nickName = Property("")
  val email    = Property("")
  val password = Property("")

final class Post:
  val id     = Property(UUID.randomUUID())
  val author = Property(Option.empty[User])
  val title  = Property("")
  val text   = Property("")
```

```scala src=guides/property/src/test/scala/guides/property/PolicySuite.scala#sections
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
```

- `readable(p)` and `writable(p)` allow everyone; `readable(p, rule)` and `writable(p, rule)` allow where the rule does.
  A property declared `ReadOnlyProperty` cannot be `writable`: the compiler says so.
- `hidden(p)` decides that nobody reads or writes it.
- `ownedBy(path)` names the owner: a path of stored values that ends at the principal's type. An object whose type has
  no `ownedBy` takes the owner of the object that holds it.
- `default(read, write)` covers the members the type declares itself and no grant names.
- A section for a trait applies to every class that implements it.

## Building and asking

```scala src=guides/property/src/test/scala/guides/property/PolicySuite.scala#build
val policy: Policy[Caller, UUID] = Policy.build(PropertyResolver(), Access)(Rules.users, Rules.posts)
```

Build the policy at start-up: a property of a type with rules that nothing decides fails the build, with every problem
at once.

```scala src=guides/property/src/test/scala/guides/property/PolicySuite.scala#closed
val forgotten = rules[User] { u =>
  ownedBy(u.id)
  readable(u.id); readable(u.nickName); readable(u.email)
} // the password is decided by nothing
val failure = intercept[PolicyException](Policy.build(PropertyResolver(), Access)(forgotten))
val problems = failure.problems // one line per problem: the type, the property and what is missing
```

```text
User.password (declared in User): add readable, writable or hidden to rules[User], or a default
```

A *session* holds one caller's decisions for one request. `on(object)` enters an object, and asks per property:

```scala src=guides/property/src/test/scala/guides/property/PolicySuite.scala#decide
val asAnn   = policy.session(Caller(Some(ann.id.get), Set.empty))
val asBob   = policy.session(Caller(Some(bob.id.get), Set.empty))
val asAdmin = policy.session(Caller(Some(UUID.randomUUID()), Set("Administrator")))
val email   = PropertyPath[User](_.email)

asAnn.on(ann).mayRead(email)   // true: the owner
asBob.on(ann).mayRead(email)   // false
asAdmin.on(ann).mayRead(email) // true: an administrator
asAdmin.on(ann).mayWrite(email) // false: only the owner writes it
```

`policy.describe` prints every decision, one line per property, which a test can pin as a golden file so that a
review sees each change of the policy:

```scala src=guides/property/src/test/scala/guides/property/PolicySuite.scala#describe
policy.describe // one line per class and property: a golden file for reviews
```

```text
Post:          ownedBy Post.author.id
Post.id:       read everyone (default), write owner (default)
Post.author:   read everyone (default), write owner (default)
Post.title:    read everyone (default), write owner (default)
Post.text:     read everyone (default), write owner (default)
User:          ownedBy User.id
User.id:       read everyone, write -
User.nickName: read everyone, write owner
User.email:    read owner || administrator, write owner
User.password: hidden
```

## Facts: what a decision needs from the database

A decision never loads anything. What a rule reads beyond the object and the caller is a *fact*, and
`session.prepare(root)` loads the facts a walk over `root` will need, one loader call per fact, before the decisions.
`root` may be one object or a page of them. A session gets its loaders with `using`.

The fact every vocabulary has is `sharing`, the owners' choices that `managed` reads. Here the owner of a profile
chooses who reads the phone number:

```scala src=guides/property/src/main/scala/guides/property/Model.scala#profile
final class Profile:
  val id    = Property(UUID.randomUUID())
  val phone = Property("")
```

```scala src=guides/property/src/test/scala/guides/property/PolicySuite.scala#managed
object Shared:
  val phone = Managed("phone") // not public: by default only the owner reads it

  val profiles = rules[Profile] { p =>
    ownedBy(p.id)
    readable(p.id)
    readable(p.phone, managed(phone)); writable(p.phone, owner)
  }
```

```scala src=guides/property/src/test/scala/guides/property/PolicySuite.scala#prepare
val policy = Policy.build(PropertyResolver(), Access)(Shared.profiles)

// The store of the owners' choices: Ann shares her phone number with Bob.
val stored = Map(SharingKey(ann.id.get, "phone") -> Sharing(everyone = false, principals = Set(bob)))
val store: FactLoader[SharingKey[UUID], Sharing[UUID]] = questions => stored.filter((key, _) => questions(key))

val asBob = policy.session(Caller(Some(bob), Set.empty)).using(Access.sharing, store)
asBob.prepare(ann)                                      // loads what the decisions on ann will read
asBob.on(ann).mayRead(PropertyPath[Profile](_.phone)) // true
```

A decision that needs a fact nobody loaded fails with `FactNotLoaded`, naming the fact and the property, unless the
session's `onMissing` says to deny or to load instead. On Node.js `prepareAsync` takes loaders that answer with a
`Future`. The JSON mapper's bridge calls `prepare` itself; the ORM keeps the sharings in a table of its own
(`PolicySharings`).

## Conditions for queries

`session.condition(path)` gives the same rule as a condition over rows: `Always`, `Never`, `OwnerIs`, `Shared`,
combinations of them, and `Opaque` for a rule a database cannot evaluate (a `test`, an `asks`). The ORM's adapter turns
it into a predicate of its query; it refuses an opaque condition, and `condition.strict` replaces each opaque part so
that nothing the decision would refuse is admitted.

A search filters by a property only together with that property's condition, and sorts by a key from the request
only where the caller may read it on every row.

## Recipes

### A field only administrators see

Grant the read to a caller rule such as `administrator`, as `rules[User]` above does for `email`, and keep the write
to the owner. With the [JSON mapper's bridge](../json-mapper/index.md#only-what-the-caller-may-see), the document for
any other caller has no `email` at all, and a document that sets it is refused.

### Let users choose who sees a field

`managed(setting)` reads the owner's own sharing of the setting, as the profile's phone number above: stored, it
admits everyone or the principals it names; not stored, the setting's default decides (`Managed("nickName",
public = true)` is visible to everyone until the owner says otherwise). On an object being created, `managed` says no
without asking: grant `whileNew` as well where the creator must write the field.

### The policy in a CDI application

`scala-ee-property-policy-cdi` adds `PolicyCaller`, a request-scoped holder that the authentication's filter sets
once per request, and the request-scoped `PolicySession` built from the application's one `Policy` bean. The
application produces the policy as a singleton.

## What is not in it

Rules that depend on the route by which an object was reached; hiding whole elements of a collection or rows; and
evaluation in the browser, where the client uses the mapper's `permitAll` and the server decides.

<!-- pages: written by docsSync -->

---

[← Property](index.md) · [Contents](../../SUMMARY.md) · [CDI →](../cdi/index.md)
