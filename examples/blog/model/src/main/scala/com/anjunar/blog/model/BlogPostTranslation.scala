package com.anjunar.blog.model

import java.time.Instant

import com.anjunar.scalaee.json.mapper.annotation.JsonProperty
import com.anjunar.scalaee.orm.{BeforeSave, Column, JoinTable, Ref, Required, Root, SchemaId, Table, Unique}
import com.anjunar.scalaee.property.{Property, SetProperty}
import com.anjunar.scalaee.validation.constraints.{NotBlank, Size}

/** A post's German text (chapter 21): English stays on the post. A root of its own with its own version, so that a
  * translator and the post's editor never overwrite each other; it is published apart from the post, and a reader sees
  * it only while both are published.
  */
// #translation
@SchemaId("ab210001")
@Table("blog_post_translation")
@Unique("uq_blog_post_translation_locale", "post", "locale")
class BlogPostTranslation extends Root, Linked, BeforeSave:

  @Required
  @Column("post_id")
  @SchemaId("ab210004")
  val post = Property[Ref[BlogPost]](Ref.empty)
// #translation

  @JsonProperty
  @Column(length = 2)
  @SchemaId("ab210005")
  val locale = Property[String](BlogPostTranslation.Locale)

  @JsonProperty
  @NotBlank
  @Size(min = 3, max = 180)
  @Column(length = 180)
  @SchemaId("ab210006")
  val title = Property[String]("")

  @JsonProperty
  @Size(max = 300)
  @Column(length = 300)
  @SchemaId("ab210007")
  val summary = Property[Option[String]](None)

  @JsonProperty
  @Size(max = 100000)
  @SchemaId("ab210008")
  val content = Property[String]("")

  @JsonProperty
  @SchemaId("ab210009")
  val published = Property[Boolean](false)

  @JoinTable("blog_post_translation_media", "translation_id", "media_id")
  @SchemaId("ab210010")
  val inlineMedia = SetProperty[Ref[Media]]()

  @Column("updated_at")
  @SchemaId("ab240002")
  val updatedAt = Property[Instant](Instant.EPOCH)

  override def beforeSave(inserting: Boolean): Unit = updatedAt.set(Instant.now())

object BlogPostTranslation:
  /** The one translation this blog has; English is the post's own text. */
  val Locale = "de"
