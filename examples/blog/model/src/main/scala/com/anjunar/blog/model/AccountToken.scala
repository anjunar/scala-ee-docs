package com.anjunar.blog.model

import java.time.Instant

import com.anjunar.scalaee.orm.{Column, Root, SchemaId, Table, Unique}
import com.anjunar.scalaee.property.Property
import com.anjunar.scalaee.validation.constraints.{Email, NotBlank, Size}

/** A one-time token sent by mail (chapter 17): confirms a new account's address or allows a password reset. Only its
  * SHA-256 digest is stored, so a database dump does not hand out sign-ins; one per address and purpose, valid for 30
  * minutes, bound to the account's authentication version so that a reset ends every older token.
  */
@SchemaId("bc12e601")
@Table("blog_account_token")
@Unique("uq_blog_account_token_digest", "digest")
@Unique("uq_blog_account_token_email_purpose", "email", "purpose")
class AccountToken extends Root:

  @NotBlank
  @Size(min = 64, max = 64)
  @Column(length = 64)
  @SchemaId("bc12e602")
  val digest = Property[String]("")

  @Email
  @NotBlank
  @Column(length = 254)
  @SchemaId("bc12e603")
  val email = Property[String]("")

  @Column(length = 16)
  @SchemaId("bc12e604")
  val purpose = Property[TokenPurpose](TokenPurpose.REGISTER)

  @Column("expires_at")
  @SchemaId("bc12e605")
  val expiresAt = Property[Instant](Instant.EPOCH)

  @Column("authentication_version")
  @SchemaId("bc12e606")
  val authenticationVersion = Property[Long](-1L)

object AccountToken:
  val LifetimeSeconds: Long = 30 * 60L

  /** 32 random bytes in URL-safe Base64 without padding. */
  def wellFormed(token: String): Boolean = token != null && token.matches("[A-Za-z0-9_-]{43}")
