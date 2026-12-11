package com.anjunar.blog.server.platform

import java.util.Base64

/** Passwords as the original stored them (`pbkdf2-sha256$600000$salt$hash`, URL-safe Base64), so that accounts move
  * over unchanged. The derivation is the platform's ([[Crypto]]).
  */
object PasswordHash:
  private val iterations = 600000
  private val encoder    = Base64.getUrlEncoder.withoutPadding()
  private val decoder    = Base64.getUrlDecoder

  def create(password: String): String =
    val salt = Crypto.randomBytes(16)
    s"pbkdf2-sha256$$$iterations$$${encoder.encodeToString(salt)}$$${encoder.encodeToString(derive(password, salt))}"

  def verify(password: String, stored: String): Boolean =
    if password == null || password.length > 128 || stored == null || stored.length > 200 then false
    else
      val parts = stored.split("\\$", -1)
      if parts.length != 4 || parts(0) != "pbkdf2-sha256" || parts(1) != iterations.toString then false
      else
        try
          val salt     = decoder.decode(parts(2))
          val expected = decoder.decode(parts(3))
          salt.length == 16 && expected.length == 32 && Crypto.constantTimeEquals(expected, derive(password, salt))
        catch case _: IllegalArgumentException => false

  /** A hash no password matches: an unknown address costs the same derivation as a known one. Two first callers on
    * the JVM may each make one; either serves.
    */
  @volatile private var decoyHash: String = null
  def decoy: String =
    if decoyHash == null then decoyHash = create("an-unusable-random-account-" + Crypto.newToken())
    decoyHash

  private def derive(password: String, salt: Array[Byte]): Array[Byte] =
    Crypto.pbkdf2Sha256(password, salt, iterations, 32)
