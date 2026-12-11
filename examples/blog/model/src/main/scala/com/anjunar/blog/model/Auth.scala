package com.anjunar.blog.model

import com.anjunar.scalaee.json.mapper.annotation.JsonProperty
import com.anjunar.scalaee.reflection.annotation.reflect

/** Who the browser is signed in as, the token every changing request has to carry (`X-CSRF-Token`), and the links to
  * what the caller may open: the editorial pages only for an administrator.
  */
@reflect
final case class SessionState(
    @JsonProperty csrfToken: String,
    @JsonProperty account: Option[Account] = None
) extends Linked

@reflect
final case class LoginRequest(@JsonProperty email: String, @JsonProperty password: String)

@reflect
final case class EmailRequest(@JsonProperty email: String)

@reflect
final case class TokenPasswordRequest(@JsonProperty token: String, @JsonProperty password: String)

/** `accepted` for a requested link, whether or not the address has an account; `completed` for a used one. */
@reflect
final case class RecoveryResult(@JsonProperty outcome: String)

object Passwords:
  val MinLength = 15
  val MaxLength = 128

  /** A new password: 15 to 128 characters, not only blanks. */
  def acceptable(password: String): Boolean =
    password != null && password.length >= MinLength && password.length <= MaxLength && !password.isBlank
