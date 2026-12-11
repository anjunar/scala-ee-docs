package com.anjunar.blog.server

import com.anjunar.blog.server.platform.Env

/** The server's settings, from the environment (the original's environment variables where it had them):
  *
  *  - `BLOG_DATABASE_URL`  node-postgres's connection string; default the laboratory cluster on 127.0.0.1:54329
  *  - `BLOG_DATABASE_POOL` connections to PostgreSQL kept open; default 8
  *  - `BLOG_HOST`, `BLOG_PORT` where the server listens; default 127.0.0.1:8095
  *  - `BLOG_PUBLIC_ORIGIN` the origin that links in mails, feeds and the sitemap name; default from host and port
  *  - `BLOG_WEB_ROOT`      the browser's files (`target/app/web`); `BLOG_SSR_MODULE` the pages' module for rendering
  *  - `BLOG_SMTP_HOST`, `BLOG_SMTP_PORT`, `BLOG_SMTP_MODE` (`starttls`, or `local` for an unencrypted relay on this
  *    machine, port 1025), `BLOG_SMTP_USERNAME`, `BLOG_SMTP_PASSWORD`, `BLOG_MAIL_FROM`: the account mails' relay, as in
  *    the original; without `BLOG_SMTP_HOST` registration and password resets answer 503
  *  - `BLOG_ADMIN_EMAIL`, `BLOG_ADMIN_PASSWORD` an administrator created at the start unless the address has an account
  *  - `BLOG_COOKIE_SECURE` `false` to send the session cookie over plain HTTP; `true` by default
  */
final case class ServerConfig(
    databaseUrl: String,
    databasePool: Int,
    host: String,
    port: Int,
    publicOrigin: String,
    webRoot: Option[String],
    ssrModule: Option[String],
    mail: Option[MailConfig],
    adminEmail: Option[String],
    adminPassword: Option[String],
    secureCookies: Boolean
)

/** The account mails' relay: STARTTLS, or (`local`) an unencrypted relay on this machine such as a mail catcher. */
final case class MailConfig(
    host: String,
    port: Int,
    from: String,
    startTls: Boolean,
    username: Option[String],
    password: Option[String]
)

object ServerConfig:

  def env(name: String): Option[String] = Env.get(name)

  def load(): ServerConfig =
    val host = env("BLOG_HOST").getOrElse("127.0.0.1")
    val port = env("BLOG_PORT").flatMap(_.toIntOption).getOrElse(8095)
    ServerConfig(
      databaseUrl = env("BLOG_DATABASE_URL").getOrElse("postgres://postgres@127.0.0.1:54329/scala_ee_blog"),
      databasePool = env("BLOG_DATABASE_POOL").flatMap(_.toIntOption).filter(n => n >= 1 && n <= 64).getOrElse(8),
      host = host,
      port = port,
      publicOrigin = env("BLOG_PUBLIC_ORIGIN")
        .getOrElse(s"http://${if host == "0.0.0.0" then "127.0.0.1" else host}:$port")
        .stripSuffix("/"),
      webRoot = env("BLOG_WEB_ROOT"),
      ssrModule = env("BLOG_SSR_MODULE"),
      mail = env("BLOG_SMTP_HOST").map(mail),
      adminEmail = env("BLOG_ADMIN_EMAIL"),
      adminPassword = env("BLOG_ADMIN_PASSWORD"),
      secureCookies = env("BLOG_COOKIE_SECURE").getOrElse("true") match
        case "true"  => true
        case "false" => false
        case _       => throw new IllegalArgumentException("BLOG_COOKIE_SECURE must be true or false")
    )

  private val localHosts = Set("127.0.0.1", "localhost", "[::1]", "::1")

  private def mail(host: String): MailConfig =
    val local = env("BLOG_SMTP_MODE").getOrElse("starttls") match
      case "starttls" => false
      case "local"    => true
      case _          => throw new IllegalArgumentException("BLOG_SMTP_MODE must be starttls or local")
    require(!local || localHosts.contains(host), "Unencrypted SMTP is restricted to localhost")
    val port = env("BLOG_SMTP_PORT").getOrElse(if local then "1025" else "587").toInt
    require(port >= 1 && port <= 65535, "Invalid SMTP port")
    val from     = env("BLOG_MAIL_FROM").getOrElse(throw new IllegalArgumentException("BLOG_MAIL_FROM is required"))
    val username = env("BLOG_SMTP_USERNAME")
    val password = env("BLOG_SMTP_PASSWORD")
    require(username.isDefined == password.isDefined, "Configure both SMTP username and password")
    MailConfig(host, port, from, !local, username, password)
