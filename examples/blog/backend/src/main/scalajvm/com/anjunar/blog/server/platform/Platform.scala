package com.anjunar.blog.server.platform

import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files as NioFiles, Path}
import java.security.{MessageDigest, SecureRandom}
import java.util.{Base64, HexFormat}
import java.util.zip.Inflater
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

import com.anjunar.scalaee.mail.smtp.Connector
import com.anjunar.scalaee.mail.smtp.jvm.JsseConnector
import com.anjunar.scalaee.orm.jdbc.JdbcSource
import com.anjunar.scalaee.orm.spi.ConnectionSource
import org.postgresql.ds.PGSimpleDataSource

/** The process's environment. */
object Env:
  def get(name: String): Option[String] = Option(System.getenv(name)).map(_.trim).filter(_.nonEmpty)

/** Hashes, random tokens and password derivation, on the JDK. */
object Crypto:
  private val random  = new SecureRandom()
  private val encoder = Base64.getUrlEncoder.withoutPadding()

  def randomBytes(size: Int): Array[Byte] =
    val bytes = new Array[Byte](size)
    random.nextBytes(bytes)
    bytes

  /** 32 random bytes, URL-safe Base64 without padding: 43 characters. */
  def newToken(): String = encoder.encodeToString(randomBytes(32))

  def sha256Hex(value: String): String =
    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(UTF_8)))

  def constantTimeEquals(a: Array[Byte], b: Array[Byte]): Boolean = MessageDigest.isEqual(a, b)

  def pbkdf2Sha256(password: String, salt: Array[Byte], iterations: Int, bytes: Int): Array[Byte] =
    val spec = new PBEKeySpec(password.toCharArray, salt, iterations, bytes * 8)
    try SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded
    finally spec.clearPassword()

/** The files the server serves (the browser's bundle). */
object Files:
  def exists(path: String): Boolean   = NioFiles.exists(Path.of(path))
  def isFile(path: String): Boolean   = NioFiles.isRegularFile(Path.of(path))
  def read(path: String): Array[Byte] = NioFiles.readAllBytes(Path.of(path))

/** zlib's inflate, at most `maxOutput` bytes; a failure throws. */
object Inflate:
  def apply(data: Array[Byte], maxOutput: Long): Array[Byte] =
    val inflater = new Inflater()
    try
      inflater.setInput(data)
      val out    = new ByteArrayOutputStream()
      val buffer = new Array[Byte](64 * 1024)
      while !inflater.finished() do
        val n = inflater.inflate(buffer)
        if n == 0 && (inflater.needsInput() || inflater.needsDictionary()) then
          throw new IllegalArgumentException("truncated zlib stream")
        out.write(buffer, 0, n)
        if out.size().toLong > maxOutput then throw new IllegalArgumentException("zlib stream too large")
      out.toByteArray
    finally inflater.end()

/** Work after the request, on a virtual thread of its own (the account mails). */
object Background:
  def run(body: () => Unit): Unit =
    Thread.ofVirtual().name("account-mail").start(() => body())
    ()

// #mail-transport
/** The SMTP relay's connection: the JDK's sockets and TLS. */
object MailTransport:
  def connector(): Connector = new JsseConnector()
// #mail-transport

/** pgJDBC for `url`, written as node-postgres reads it (`postgres://user[:password]@host:port/database`), so that both
  * platforms take the same setting; up to `size` connections kept open (more are opened while more requests wait).
  */
object DatabaseSource:
  def open(url: String, size: Int): ConnectionSource =
    val uri        = URI.create(url)
    val dataSource = new PGSimpleDataSource()
    dataSource.setServerNames(Array(uri.getHost))
    dataSource.setPortNumbers(Array(if uri.getPort > 0 then uri.getPort else 5432))
    dataSource.setDatabaseName(uri.getPath.stripPrefix("/"))
    Option(uri.getUserInfo).foreach { info =>
      val parts = info.split(":", 2)
      dataSource.setUser(parts(0))
      if parts.length == 2 then dataSource.setPassword(parts(1))
    }
    JdbcSource.over(dataSource, maxIdle = size)
