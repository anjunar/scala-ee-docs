package com.anjunar.blog.model

import com.anjunar.scalaee.json.mapper.annotation.JsonProperty
import com.anjunar.scalaee.orm.{Column, Root, SchemaId, Table, Unique}
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.validation.constraints.{Email, NotBlank, Size}

/** A person who can sign in. The wire carries id, version, email, role and display name, never the password's hash, the
  * authentication version or the lock. Only the display name is ever written from a document (the authors' editor);
  * email and role change through their own commands.
  */
// #account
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
// #account

object Account:
  /** The form an address is stored and compared in. */
  def canonicalEmail(value: String): String = Option(value).getOrElse("").trim.toLowerCase(java.util.Locale.ROOT)
