package com.anjunar.blog.server

import com.anjunar.blog.model.{Account, AccountRole, Passwords}
import com.anjunar.blog.server.platform.PasswordHash
import com.anjunar.scalaee.cdi.se.SeContainer
import com.anjunar.scalaee.orm.*

/** The first administrator (the original's `BootstrapAdminMain`): with `BLOG_ADMIN_EMAIL` and `BLOG_ADMIN_PASSWORD`
  * set, an administrator with that address is created at the start unless the address has an account already.
  */
object Bootstrap:
  def run(container: SeContainer): Unit =
    val config = container.select[ServerConfig].get
    for
      rawEmail <- config.adminEmail
      password <- config.adminPassword
    do
      require(Passwords.acceptable(password), "BLOG_ADMIN_PASSWORD needs 15 to 128 characters")
      val email = Account.canonicalEmail(rawEmail)
      // #bootstrap
      container.select[Database].get.session {
        val session = Session.current
        if session.query[Account].where(_.email === email).option.isEmpty then
          val account = new Account
          account.email.set(email)
          account.role.set(AccountRole.ADMIN)
          account.displayName.set(Some("Administrator"))
          account.passwordHash.set(PasswordHash.create(password))
          session.save(account)
          println(s"Created the administrator $email")
      }
      // #bootstrap
