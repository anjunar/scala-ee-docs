# 1. The model

The blog's model is a handful of classes in the module `model`, which the server and the browser both compile. A class
holds its data in Property values, says how it is stored with the ORM's annotations, what is valid with Validation's
constraints, and what goes on the wire with the JSON mapper's.

## The build of the model

```sbt src=blog/build.sbt#model
lazy val model = projectMatrix
  .in(file("model"))
  .withId("model")
  .enablePlugins(ScalaEeReflectionPlugin)
  .settings(
    name            := "scala-ee-blog-model",
    reflectionScope := ReflectionScope.Annotated,
    libraryDependencies ++= Seq(
      "com.anjunar" %% "scala-ee-orm-api"     % scalaEeV,
      "com.anjunar" %% "scala-ee-json-mapper" % scalaEeV,
      "com.anjunar" %% "scala-ee-validation"  % scalaEeV,
      "com.anjunar" %% "scala-ee-jax-rs-api"  % scalaEeV,
      munit
    )
  )
```

The model depends only on APIs: the ORM's annotations and `Root`, the mapper, Validation and the JAX-RS annotations of
the contracts (chapter 3). It is built for the JVM and for Scala.js, so the server on either platform and the
browser read the same classes. `reflectionScope := Annotated` describes the classes the family looks at: the roots,
what carries `@reflect`, and what their signatures reach.

## A root

```scala src=blog/model/src/main/scala/com/anjunar/blog/model/BlogTag.scala#tag
@SchemaId("fa617029")
@Table("blog_tag")
@Unique("uq_blog_tag_slug", "slug")
class BlogTag extends Root, Linked:

  @JsonProperty
  @NotBlank
  @Size(min = 2, max = 80)
  @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$")
  @Column(length = 80)
  @SchemaId("e426902b")
  val slug = Property[String]("")

  @JsonProperty
  @NotBlank
  @Size(min = 2, max = 80)
  @Column(length = 80)
  @SchemaId("5aa14e09")
  val name = Property[String]("")
```

* `Root` makes the class an aggregate root of the ORM: it has its own `id` (a UUID, assigned when the object is
  made) and `version`, its own row in `blog_tag`, and it is loaded and saved as a whole.
* Each member is a `Property`. The ORM maps it to a column named in snake case (`slug`, `name`), or as `@Column`
  says.
* `@NotBlank`, `@Size` and `@Pattern` are checked by the server's mapper as it reads a request and by the
  browser's forms as the values change: one set of constraints for both.
* `@JsonProperty` puts a member on the wire. The mapper is set to `BindingMode.Annotated` (chapter 4), so a member
  without it is never sent or read.
* `@SchemaId` gives the class and each member a fixed identity in the schema. When a member is renamed later, the
  schema manager sees a rename, not a drop and an add (chapter 2).
* `@Unique` is a unique key over members, which the database enforces.
* `Linked` adds the links an answer carries (chapter 6).

## The post

A post is the blog's main root:

```scala src=blog/model/src/main/scala/com/anjunar/blog/model/BlogPost.scala#post
@SchemaId("d4f39c20")
@Table("blog_post")
@Unique("uq_blog_post_slug", "slug")
class BlogPost extends Root, Linked, BeforeSave:

  @JsonProperty
  @NotBlank
  @Size(min = 3, max = 220)
  @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$")
  @Column(length = 220)
  @SchemaId("682d9ace")
  val slug = Property[String]("")

  @JsonProperty
  @NotBlank
  @Size(min = 3, max = 180)
  @Column(length = 180)
  @SchemaId("46fdb02a")
  val title = Property[String]("")
```

Its relations to other roots are references, `Ref[A]`. A reference holds the other root's id, and on the wire it is
`{"id": …}`: a post never carries its author or its tags inside it.

```scala src=blog/model/src/main/scala/com/anjunar/blog/model/BlogPost.scala#post-references
/** Empty for older posts and for work no one is assigned to. */
@JsonProperty
@Column("author_id")
@SchemaId("6a1eab40")
val author = Property[Ref[Account]](Ref.empty)

/** Shared tags: removing one from a post never deletes the tag. */
@JsonProperty
@Size(max = 20)
@JoinTable("blog_post_tag", "post_id", "tag_id")
@OrderBy("slug")
@SchemaId("42b9d1ef")
val tags = SetProperty[Ref[BlogTag]]()

@JsonProperty
@Column("cover_image_id")
@SchemaId("ad182001")
val coverImage = Property[Ref[Media]](Ref.empty)
```

* `Property[Ref[Account]]` is a column, `author_id`, that holds the author's id; `Ref.empty` is no author.
* `SetProperty[Ref[BlogTag]]` is a join table, `blog_post_tag`. Removing a tag from a post deletes the row of the join
  table, never the tag.
* `@Size(max = 20)` on a collection bounds its size.

What a reader needs beyond the stored members, the language of the text and the author as a reader sees them, the
server adds to an answer in members that are not stored:

```scala src=blog/model/src/main/scala/com/anjunar/blog/model/BlogPost.scala#post-transient
/** The language the answer's title, summary and content are in: `de` when a reader asked for the published German
  * translation, else `en`.
  */
@Transient
@JsonProperty
var contentLocale: String = BlogPost.DefaultLocale

/** The languages a reader can read the post in. */
@Transient
@JsonProperty
var availableLocales: Vector[String] = Vector(BlogPost.DefaultLocale)

/** The author as a reader sees them. */
@Transient
@JsonProperty
var writer: Option[AuthorSummary] = None
```

`@Transient` keeps the ORM away from a member; `@JsonProperty` still sends it. A root can react to its own life cycle:

```scala src=blog/model/src/main/scala/com/anjunar/blog/model/BlogPost.scala#post-hook
def published: Boolean = status.get == BlogPostStatus.PUBLISHED

override def beforeSave(inserting: Boolean): Unit = updatedAt.set(Instant.now())
```

`beforeSave` runs before a root is inserted or updated, and what it sets is written with the rest; an unchanged root
gets no call.

## A root that refers to another

A post's German text is a root of its own, so that a translator and the post's editor never overwrite each other's
work: each has its own version.

```scala src=blog/model/src/main/scala/com/anjunar/blog/model/BlogPostTranslation.scala#translation
@SchemaId("ab210001")
@Table("blog_post_translation")
@Unique("uq_blog_post_translation_locale", "post", "locale")
class BlogPostTranslation extends Root, Linked, BeforeSave:

  @Required
  @Column("post_id")
  @SchemaId("ab210004")
  val post = Property[Ref[BlogPost]](Ref.empty)
```

`@Required` makes the reference mandatory, and `@Unique("…", "post", "locale")` allows one translation per post and
language. The ORM's other way, an entity owned by its root with `@Owner`, suits parts that are always saved with their
root, such as the lines of an order ([ORM guide](../guides/orm/index.md#owned-entities-and-their-owner)).

## What stays on the server

An account carries what only the server may see:

```scala src=blog/model/src/main/scala/com/anjunar/blog/model/Account.scala#account
@SchemaId("b971c302")
@Table("blog_account")
@Unique("uq_blog_account_email", "email")
class Account extends Root, Linked:

  @JsonProperty
  @Email
  @NotBlank
  @Size(max = 254)
  @Column(length = 254)
  @SchemaId("0161ccea")
  val email = Property[String]("")

  @JsonProperty
  @Column(length = 16)
  @SchemaId("b3421d61")
  val role = Property[AccountRole](AccountRole.READER)

  @JsonProperty
  @Size(min = 2, max = 80)
  @Column("display_name", length = 80)
  @SchemaId("c81a429f")
  val displayName = Property[Option[String]](None)

  @NotBlank
  @Column("password_hash", length = 200)
  @SchemaId("0f26bca3")
  val passwordHash = Property[String]("")

  @Column("authentication_version")
  @SchemaId("18b98034")
  val authenticationVersion = Property[Long](0L)

  @SchemaId("7672ca31")
  val locked = Property[Boolean](false)

  def administrator: Boolean = role.get == AccountRole.ADMIN
```

`passwordHash`, `authenticationVersion` and `locked` have no `@JsonProperty`, so no answer ever carries them and no
request can set them. Chapter 4 shows the members that are sent but never read back.

## What the model holds, in all

| Class | Kind | What it is |
|---|---|---|
| `BlogPost` | root | a post: English text, status, author, tags, cover |
| `BlogPostTranslation` | root | the German text of a post, published apart from it |
| `BlogTag` | root | a shared topic |
| `Account` | root | a person who can sign in, with role and password hash |
| `AccountToken` | root | a one-time link for registration or a password reset |
| `Media` | root | an uploaded image |
| `MediaData` | root | the bytes of an image, apart from its description, never sent as JSON |
| `BlogPostSummary`, `AuthorSummary`, `TagSummary`, `MediaSummary` | wire classes | what a list or an answer shows of a root |
| `Page[E]`, `Link`, `Linked` | wire classes | a page of a list, and the links of an answer |

Next: [2. The database](database.md).

<!-- pages: written by docsSync -->

---

[← A blog, step by step](index.md) · [Contents](../SUMMARY.md) · [2. The database →](database.md)
