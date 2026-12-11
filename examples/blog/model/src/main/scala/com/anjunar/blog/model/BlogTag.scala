package com.anjunar.blog.model

import com.anjunar.scalaee.json.mapper.annotation.JsonProperty
import com.anjunar.scalaee.orm.{Column, Root, SchemaId, Table, Unique}
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.validation.constraints.{NotBlank, Pattern, Size}

/** A shared topic. Posts name tags; removing a tag from a post never deletes the tag. */
// #tag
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
// #tag
