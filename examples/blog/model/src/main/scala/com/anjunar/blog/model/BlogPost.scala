package com.anjunar.blog.model

import java.time.Instant

import com.anjunar.scalaee.json.mapper.annotation.JsonProperty
import com.anjunar.scalaee.orm.{BeforeSave, Column, JoinTable, OrderBy, Ref, Root, SchemaId, Table, Transient, Unique}
import com.anjunar.scalaee.property.{Property, SetProperty}
import com.anjunar.scalaee.reflection.annotation.reflect
import com.anjunar.scalaee.validation.constraints.{NotBlank, Pattern, Size}

/** A post: English text with an optional German translation ([[BlogPostTranslation]]), a draft until an editor
  * publishes it. Its author, tags and cover are references, which go on the wire as `{"id": …}`; what a reader sees
  * of them (the author's name, the tags' names, the cover's size) the server adds as the summaries below.
  */
// #post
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
// #post

  @JsonProperty
  @Size(max = 100000)
  @SchemaId("7b20efc1")
  val content = Property[String]("")

  @JsonProperty
  @Column("content_format", length = 16)
  @SchemaId("ad191001")
  val contentFormat = Property[ContentFormat](ContentFormat.MARKDOWN)

  /** The uploads the content of either language shows; the server keeps it from the documents. */
  @JoinTable("blog_post_media", "post_id", "media_id")
  @SchemaId("ad191002")
  val inlineMedia = SetProperty[Ref[Media]]()

  @JsonProperty
  @Column(length = 24)
  @SchemaId("cf271a06")
  val status = Property[BlogPostStatus](BlogPostStatus.DRAFT)

  @JsonProperty
  @Column("published_at")
  @SchemaId("398bfd50")
  val publishedAt = Property[Option[Instant]](None)

  @JsonProperty
  @Size(max = 300)
  @Column(length = 300)
  @SchemaId("0ca6e520")
  val summary = Property[Option[String]](None)

  // #post-references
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
  // #post-references

  @JsonProperty
  @Size(max = 300)
  @Column("cover_alt", length = 300)
  @SchemaId("ad182002")
  val coverAlt = Property[Option[String]](None)

  @JsonProperty
  @Column("updated_at")
  @SchemaId("ab240001")
  val updatedAt = Property[Instant](Instant.EPOCH)

  // #post-transient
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
  // #post-transient

  /** The tags with their slugs and names, in slug order. */
  @Transient
  @JsonProperty
  var tagSummaries: Vector[TagSummary] = Vector.empty

  /** The cover's description. */
  @Transient
  @JsonProperty
  var cover: Option[MediaSummary] = None

  // #post-hook
  def published: Boolean = status.get == BlogPostStatus.PUBLISHED

  override def beforeSave(inserting: Boolean): Unit = updatedAt.set(Instant.now())
  // #post-hook

object BlogPost:
  val DefaultLocale = "en"
  val Locales       = Vector("en", "de")

/** An author's name as a post shows it; the address stays private. */
@reflect
final case class AuthorSummary(@JsonProperty id: String, @JsonProperty displayName: Option[String])

@reflect
final case class TagSummary(@JsonProperty id: String, @JsonProperty slug: String, @JsonProperty name: String)

@reflect
final case class MediaSummary(
    @JsonProperty id: String,
    @JsonProperty name: String,
    @JsonProperty contentType: String,
    @JsonProperty width: Int,
    @JsonProperty height: Int,
    @JsonProperty byteSize: Long
):
  def source: String = s"/service/media/$id"

/** A row of a post list: no content, the texts in the language asked for. */
@reflect
final case class BlogPostSummary(
    @JsonProperty id: String,
    @JsonProperty version: Long,
    @JsonProperty slug: String,
    @JsonProperty title: String,
    @JsonProperty summary: Option[String],
    @JsonProperty status: BlogPostStatus,
    @JsonProperty publishedAt: Option[Instant],
    @JsonProperty contentLocale: String = BlogPost.DefaultLocale
) extends Linked
