package com.anjunar.blog.server.platform

import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import scala.scalajs.js.typedarray.Uint8Array
import scala.scalajs.js.wasm.JSPI.allowOrphanJSAwait

import com.anjunar.scalaee.mail.smtp.Connector
import com.anjunar.scalaee.orm.node.NodePgSource
import com.anjunar.scalaee.orm.spi.ConnectionSource

@js.native
@JSImport("node:fs", JSImport.Namespace)
private object NodeFs extends js.Object:
  def readFileSync(path: String): Uint8Array = js.native
  def existsSync(path: String): Boolean       = js.native
  def statSync(path: String): js.Dynamic      = js.native

@js.native
@JSImport("node:zlib", JSImport.Namespace)
private object NodeZlib extends js.Object:
  def inflateSync(buffer: Uint8Array, options: js.Object): Uint8Array = js.native

/** The process's environment. */
object Env:
  def get(name: String): Option[String] =
    val value = js.Dynamic.global.process.env.selectDynamic(name)
    if js.isUndefined(value) || value == null then None
    else Option(value.asInstanceOf[String]).map(_.trim).filter(_.nonEmpty)

/** The files the server serves (the browser's bundle). */
object Files:
  def exists(path: String): Boolean   = NodeFs.existsSync(path)
  def isFile(path: String): Boolean   = NodeFs.existsSync(path) && NodeFs.statSync(path).isFile().asInstanceOf[Boolean]
  def read(path: String): Array[Byte] = Bytes.fromUint8(NodeFs.readFileSync(path))

/** zlib's inflate, at most `maxOutput` bytes; a failure throws. */
object Inflate:
  def apply(data: Array[Byte], maxOutput: Long): Array[Byte] =
    val options = js.Dynamic.literal(maxOutputLength = maxOutput.toDouble).asInstanceOf[js.Object]
    Bytes.fromUint8(NodeZlib.inflateSync(Bytes.toUint8(data), options))

/** Work after the request, on a turn of its own (the account mails). */
object Background:
  def run(body: () => Unit): Unit =
    val turn = js.async { body() }
    turn.`catch`[Unit]((_: Any) => ())
    ()

/** The SMTP relay's connection: node:net and node:tls. */
// #mail-transport
object MailTransport:
  def connector(): Connector = new NodeSmtpConnector
// #mail-transport

/** node-postgres's pool of `size` connections for `url` (`postgres://user@host:port/database`). */
object DatabaseSource:
  def open(url: String, size: Int): ConnectionSource = NodePgSource(url, max = size)
