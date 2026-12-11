package com.anjunar.blog.model

import java.time.Instant
import java.util.UUID

import com.anjunar.scalaee.json.mapper.annotation.JsonProperty
import com.anjunar.scalaee.orm.{Column, Required, Root, SchemaId, Table, Unique}
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.validation.constraints.{NotBlank, Size}

/** An uploaded image's description. Its bytes are a root of their own ([[MediaData]]), so that reading a post's cover
  * never reads the image. Nothing of it is written from a document: an upload is its own command.
  */
@SchemaId("ad181000")
@Table("blog_media")
class Media extends Root:

  @JsonProperty
  @NotBlank
  @Size(max = 80)
  @Column(length = 80)
  @SchemaId("ad181003")
  val name = Property[String]("")

  @JsonProperty
  @NotBlank
  @Column("content_type", length = 32)
  @SchemaId("ad181004")
  val contentType = Property[String]("")

  @JsonProperty
  @SchemaId("ad181005")
  val width = Property[Int](0)

  @JsonProperty
  @SchemaId("ad181006")
  val height = Property[Int](0)

  @JsonProperty
  @Column("byte_size")
  @SchemaId("ad181007")
  val byteSize = Property[Long](0L)

  @JsonProperty
  @Column("created_at")
  @SchemaId("ad181008")
  val createdAt = Property[Instant](Instant.EPOCH)

  @Column("owner_id")
  @SchemaId("ad181009")
  val ownerId = Property[UUID](new UUID(0L, 0L))

/** The bytes of one [[Media]]: PostgreSQL's `bytea`, in the same transaction as the description, never JSON. */
@SchemaId("ad18100b")
@Table("blog_media_data")
@Unique("uq_blog_media_data_media", "media")
class MediaData extends Root:

  @Required
  @SchemaId("ad18100c")
  val media = Property[com.anjunar.scalaee.orm.Ref[Media]](com.anjunar.scalaee.orm.Ref.empty)

  @SchemaId("ad18100a")
  val data = Property[Array[Byte]](Array.emptyByteArray)
