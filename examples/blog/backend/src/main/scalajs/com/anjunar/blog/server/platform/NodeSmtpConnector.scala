package com.anjunar.blog.server.platform

import scala.collection.mutable
import scala.scalajs.js
import scala.scalajs.js.annotation.JSImport
import scala.scalajs.js.typedarray.Uint8Array

import com.anjunar.scalaee.mail.smtp.{Connection, Connector, SmtpException, SmtpFailure, Timeouts, TlsInfo}

@js.native
@JSImport("node:net", JSImport.Namespace)
private object NodeNet extends js.Object:
  def createConnection(options: js.Object): js.Dynamic = js.native

@js.native
@JSImport("node:tls", JSImport.Namespace)
private object NodeTls extends js.Object:
  def connect(options: js.Object): js.Dynamic = js.native

/** Scala EE Mail's SMTP client on Node.js: its connector SPI is synchronous (read, write, STARTTLS), which on
  * WebAssembly with JSPI is a wait in direct style on `node:net` and `node:tls`. Scala EE Mail has a connector for the
  * JVM only (JSSE); this one fills the gap for the blog and could move into `scala-ee-mail-smtp`'s Scala.js sources.
  * TLS checks the server's certificate and host name (Node's default), TLS 1.2 at least.
  */
final class NodeSmtpConnector extends Connector:

  def connect(host: String, port: Int, implicitTls: Boolean, timeouts: Timeouts): Connection =
    val connection = new NodeSmtpConnection(host)
    if implicitTls then connection.openTls(port, timeouts.connect)
    else connection.openPlain(port, timeouts.connect)
    connection

private final class NodeSmtpConnection(host: String) extends Connection:
  private var socket: js.Dynamic        = null
  private val chunks                     = mutable.Queue.empty[Array[Byte]]
  private var offsetInHead               = 0
  private var ended                      = false
  private var failure: Option[String]    = None
  private var wake: Option[() => Unit]   = None
  private var info: Option[TlsInfo]      = None

  private def listen(target: js.Dynamic): Unit =
    socket = target
    target.on("data", (chunk: Uint8Array) => { chunks.enqueue(Bytes.fromUint8(chunk)); signal() })
    target.on("end", () => { ended = true; signal() })
    target.on("close", () => { ended = true; signal() })
    target.on("error", (error: js.Dynamic) => { failure = Some(String.valueOf(error.message)); signal() })

  private def signal(): Unit =
    val w = wake
    wake = None
    w.foreach(_())

  /** Waits until `ready` holds or `millis` pass; false on the time-out. */
  private def waitFor(millis: Int)(ready: => Boolean): Boolean =
    if ready then true
    else
      val promise = new js.Promise[Boolean]((resolve, _) =>
        val timer = js.timers.setTimeout(math.max(1, millis).toDouble)(resolve(false))
        wake = Some(() => { js.timers.clearTimeout(timer); resolve(true) })
      )
      Direct.await(promise) && (ready || waitFor(millis)(ready))

  def openPlain(port: Int, connectMillis: Int): Unit =
    var connected = false
    val target    = NodeNet.createConnection(js.Dynamic.literal(host = host, port = port))
    target.on("connect", () => { connected = true; signal() })
    listen(target)
    target.setNoDelay(true)
    if !waitFor(connectMillis)(connected || failure.nonEmpty || ended) then
      target.destroy()
      throw SmtpException(SmtpFailure.Timeout("connect"))
    failure.foreach(detail => throw SmtpException(SmtpFailure.Unreachable(s"$host:$port: $detail")))
    if !connected then throw SmtpException(SmtpFailure.Unreachable(s"$host:$port: closed"))

  def openTls(port: Int, connectMillis: Int): Unit =
    handshake(js.Dynamic.literal(host = host, port = port, servername = host, minVersion = "TLSv1.2"), connectMillis)

  private def handshake(options: js.Dynamic, millis: Int): TlsInfo =
    var secured = false
    val target  = NodeTls.connect(options.asInstanceOf[js.Object])
    target.on("secureConnect", () => { secured = true; signal() })
    listen(target)
    if !waitFor(millis)(secured || failure.nonEmpty || ended) then
      target.destroy()
      throw SmtpException(SmtpFailure.Timeout("TLS"))
    failure.foreach { detail =>
      val untrusted = detail.contains("certificate") || detail.contains("altnames") || detail.contains("CERT")
      throw SmtpException(SmtpFailure.Tls(detail, untrusted))
    }
    if !secured then throw SmtpException(SmtpFailure.ConnectionLost("TLS", "closed during the handshake"))
    val certificate = target.getPeerCertificate(true)
    val chain       = mutable.ArrayBuffer.empty[Array[Byte]]
    var current     = certificate
    while current != null && !js.isUndefined(current) && !js.isUndefined(current.raw) && chain.size < 10 do
      val raw = Bytes.fromUint8(current.raw.asInstanceOf[Uint8Array])
      if chain.lastOption.exists(_.sameElements(raw)) then current = null
      else
        chain += raw
        current = current.issuerCertificate
    val fingerprint = Option(certificate.fingerprint256).filterNot(js.isUndefined).map(_.toString).getOrElse("")
    val tls = TlsInfo(
      String.valueOf(target.getProtocol()),
      String.valueOf(target.getCipher().name),
      chain.toSeq,
      fingerprint
    )
    info = Some(tls)
    tls

  def read(buffer: Array[Byte], offset: Int, length: Int, timeoutMillis: Int): Int =
    if !waitFor(timeoutMillis)(chunks.nonEmpty || ended || failure.nonEmpty) then
      throw SmtpException(SmtpFailure.Timeout(""))
    if chunks.nonEmpty then
      val head  = chunks.head
      val count = math.min(length, head.length - offsetInHead)
      System.arraycopy(head, offsetInHead, buffer, offset, count)
      offsetInHead += count
      if offsetInHead >= head.length then
        chunks.dequeue()
        offsetInHead = 0
      count
    else
      failure.foreach(detail => throw SmtpException(SmtpFailure.ConnectionLost("", detail)))
      -1

  def write(buffer: Array[Byte], offset: Int, length: Int, timeoutMillis: Int): Unit =
    failure.foreach(detail => throw SmtpException(SmtpFailure.ConnectionLost("", detail)))
    var written = false
    var error   = Option.empty[String]
    socket.write(
      Bytes.toUint8(java.util.Arrays.copyOfRange(buffer, offset, offset + length)),
      (e: js.Dynamic) => {
        if e != null && !js.isUndefined(e) then error = Some(String.valueOf(e.message))
        written = true
        signal()
      }
    )
    if !waitFor(timeoutMillis)(written || failure.nonEmpty) then throw SmtpException(SmtpFailure.Timeout(""))
    error.orElse(failure).foreach(detail => throw SmtpException(SmtpFailure.ConnectionLost("", detail)))

  def startTls(timeoutMillis: Int): TlsInfo =
    if info.isDefined then throw SmtpException(SmtpFailure.Protocol("TLS is already active"))
    val plain = socket
    plain.removeAllListeners("data")
    plain.removeAllListeners("end")
    plain.removeAllListeners("close")
    plain.removeAllListeners("error")
    handshake(js.Dynamic.literal(socket = plain, servername = host, minVersion = "TLSv1.2"), timeoutMillis)

  def tls: Option[TlsInfo] = info

  def localAddress: Option[String] =
    Option(socket).flatMap(s => Option(s.localAddress).filterNot(js.isUndefined)).map(_.toString).map { address =>
      if address.contains(':') then s"[IPv6:${address.stripPrefix("::ffff:")}]" else s"[$address]"
    }.map(a => if a.startsWith("[IPv6:") && !a.drop(6).contains(':') then s"[${a.drop(6)}" else a)

  def close(): Unit =
    if socket != null then
      try socket.end()
      catch case _: Throwable => ()
      js.timers.setTimeout(1000)(socket.destroy())
      ()
